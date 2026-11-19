import unittest
from app.main import create_app


class Response:
    def __init__(self, data, status=200):
        self.data, self.status_code = data, status
        self.ok = status < 400
        self.reason = 'Forbidden'

    def json(self):
        return self.data


class FakeSession:
    def request(self, method, url, **kwargs):
        if url.endswith('jobs:aggregated'):
            if kwargs.get('params', {}).get('pageToken'):
                return Response({'jobs': [{'id': 'second', 'location': 'us-east1'}]})
            return Response({'jobs': [{'id': 'first', 'location': 'us-central1'}], 'nextPageToken': 'next', 'failedLocation': ['europe-west1']})
        if url.endswith('/messages'):
            return Response({'jobMessages': [{'messageText': 'worker failed'}]})
        if url.endswith('/metrics'):
            return Response({'error': {'message': 'metrics denied'}}, 403)
        if url.endswith('/entries:list'):
            return Response({'entries': [{'textPayload': 'error'}]})
        return Response({'id': 'first'})


class AppTest(unittest.TestCase):
    def setUp(self):
        self.client = create_app({'project_ids': ['allowed'], 'max_pages': 10}, FakeSession).test_client()

    def test_allowlist_blocks_other_project(self):
        self.assertEqual(self.client.get('/api/projects/other/jobs').status_code, 403)

    def test_aggregated_pagination_and_partial_region(self):
        data = self.client.get('/api/projects/allowed/jobs').get_json()
        self.assertEqual([j['id'] for j in data['jobs']], ['first', 'second'])
        self.assertEqual(data['failed_locations'], ['europe-west1'])
        self.assertFalse(data['truncated'])

    def test_partial_diagnostics(self):
        response = self.client.get('/api/projects/allowed/locations/us-central1/jobs/first')
        data = response.get_json()
        self.assertEqual(data['messages']['items'][0]['messageText'], 'worker failed')
        self.assertEqual(data['logs']['items'][0]['textPayload'], 'error')
        self.assertIn('metrics denied', data['metrics']['error'])
        self.assertEqual(data['job']['id'], 'first')

    def test_project_list_and_health(self):
        self.assertEqual(self.client.get('/api/projects').get_json()['projects'][0]['id'], 'allowed')
        self.assertEqual(self.client.get('/healthz').status_code, 200)


if __name__ == '__main__':
    unittest.main()
