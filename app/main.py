import os
import re
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.parse import quote

import google.auth
import requests
from google.auth.exceptions import DefaultCredentialsError
from google.auth.transport.requests import AuthorizedSession
from flask import Flask, abort, jsonify, request, send_from_directory
import yaml

ROOT = Path(__file__).resolve().parent.parent
VALID_ID = re.compile(r'^[a-zA-Z0-9][a-zA-Z0-9._:-]{0,254}$')


def load_config():
    env = os.getenv('APP_ENV', 'local')
    if not re.fullmatch(r'[a-zA-Z0-9_-]+', env):
        raise ValueError('Invalid APP_ENV')
    path = Path(os.getenv('APP_CONFIG', str(ROOT / 'config' / f'application-{env}.yaml')))
    with path.open() as f:
        config = yaml.safe_load(f) or {}
    if os.getenv('PROJECT_IDS') is not None:
        config['project_ids'] = [s.strip() for s in os.environ['PROJECT_IDS'].split(',') if s.strip()]
    return config


def create_app(config=None, session_factory=None):
    app = Flask(__name__, static_folder='static')
    app.config.update(load_config() if config is None else config)
    app.config.setdefault('project_ids', [])
    app.config.setdefault('project_cache_seconds', 300)
    app.config.setdefault('request_timeout_seconds', 30)
    app.config.setdefault('max_pages', 10)
    cache = {'expires': 0, 'projects': []}

    def session():
        if session_factory:
            return session_factory()
        credentials, _ = google.auth.default(scopes=['https://www.googleapis.com/auth/cloud-platform.read-only'])
        return AuthorizedSession(credentials)

    def call(method, url, **kwargs):
        try:
            response = session().request(method, url, timeout=app.config['request_timeout_seconds'], **kwargs)
        except requests.RequestException as exc:
            raise UpstreamError(503, 'Could not reach the Google API') from exc
        if not response.ok:
            try:
                message = response.json().get('error', {}).get('message', response.reason)
            except (ValueError, AttributeError):
                message = response.reason
            raise UpstreamError(response.status_code, str(message))
        return response.json()

    def pages(url, key, params=None, method='GET', body=None):
        results, token, failed_locations = [], None, []
        for _ in range(app.config['max_pages']):
            query, payload = dict(params or {}), dict(body or {})
            if token:
                (payload if method == 'POST' else query)['pageToken'] = token
            data = call(method, url, params=query, **({'json': payload} if method == 'POST' else {}))
            results.extend(data.get(key, []))
            failed_locations.extend(data.get('failedLocation', []))
            token = data.get('nextPageToken')
            if not token:
                break
        return results, bool(token), failed_locations

    def projects():
        configured = app.config['project_ids']
        if configured:
            return [{'projectId': p, 'name': p} for p in configured], False
        if cache['expires'] > time.monotonic():
            return cache['projects'], cache.get('truncated', False)
        items, truncated, _ = pages('https://cloudresourcemanager.googleapis.com/v1/projects', 'projects', {'filter': 'lifecycleState:ACTIVE', 'pageSize': 100})
        cache.update(projects=items, truncated=truncated, expires=time.monotonic() + app.config['project_cache_seconds'])
        return items, truncated

    def checked(value):
        if not VALID_ID.fullmatch(value):
            abort(400, description='Invalid identifier')
        return quote(value, safe='')

    def project_allowed(project):
        checked(project)
        available, _ = projects()
        if project not in {p.get('projectId') for p in available}:
            abort(403, description='Project is not available to this application')

    def base(project, region=None, job=None):
        project_allowed(project)
        url = 'https://dataflow.googleapis.com/v1b3/projects/' + checked(project)
        if region is not None:
            url += '/locations/' + checked(region)
        if job is not None:
            url += '/jobs/' + checked(job)
        return url

    @app.errorhandler(UpstreamError)
    def upstream_error(error):
        return jsonify(error=error.message, upstream_status=error.status), 502

    @app.errorhandler(DefaultCredentialsError)
    def credentials_error(error):
        return jsonify(error='Application default credentials are unavailable. See the README for setup.'), 503

    @app.errorhandler(400)
    @app.errorhandler(403)
    @app.errorhandler(404)
    def http_error(error):
        return jsonify(error=error.description), error.code

    @app.get('/healthz')
    def health():
        return jsonify(status='ok')

    @app.get('/')
    def index():
        return send_from_directory(app.static_folder, 'index.html')

    @app.get('/api/projects')
    def list_projects():
        items, truncated = projects()
        return jsonify(projects=sorted([{'id': p['projectId'], 'name': p.get('name', p['projectId'])} for p in items if p.get('projectId')], key=lambda p: p['id']), truncated=truncated)

    @app.get('/api/projects/<project>/jobs')
    def list_jobs(project):
        url = base(project) + '/jobs:aggregated'
        jobs, truncated, failed_locations = pages(url, 'jobs', {'pageSize': 100, 'view': 'JOB_VIEW_SUMMARY'})
        # Dataflow can return partial results if individual regions are unavailable.
        return jsonify(jobs=jobs, truncated=truncated, failed_locations=failed_locations)

    @app.get('/api/projects/<project>/locations/<region>/jobs/<job>')
    def job_details(project, region, job):
        url = base(project, region, job)
        def fetch(name):
            try:
                if name == 'job':
                    return call('GET', url, params={'view': 'JOB_VIEW_ALL'})
                if name == 'messages':
                    items, truncated, _ = pages(url + '/messages', 'jobMessages', {'pageSize': 100, 'minimumImportance': 'JOB_MESSAGE_WARNING'})
                    return {'items': items, 'truncated': truncated}
                if name == 'logs':
                    # Identifier validation above makes this Logging filter safe to construct.
                    log_filter = f'resource.type="dataflow_step" AND resource.labels.job_id="{job}" AND severity>=ERROR'
                    items, truncated, _ = pages('https://logging.googleapis.com/v2/entries:list', 'entries', method='POST', body={'resourceNames': ['projects/' + project], 'filter': log_filter, 'orderBy': 'timestamp desc', 'pageSize': 100})
                    return {'items': items, 'truncated': truncated}
                return call('GET', url + ('/metrics' if name == 'metrics' else '/executionDetails'))
            except (UpstreamError, DefaultCredentialsError) as exc:
                return {'error': str(exc)}
        names = ['job', 'messages', 'logs', 'metrics', 'execution']
        with ThreadPoolExecutor(max_workers=len(names)) as executor:
            return jsonify(dict(zip(names, executor.map(fetch, names))))

    return app


class UpstreamError(Exception):
    def __init__(self, status, message):
        self.status = status
        self.message = message
        super().__init__(f'Google API returned {status}: {message}')


app = create_app()
