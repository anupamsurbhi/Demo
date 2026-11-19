# Dataflow Explorer

A read-only developer dashboard for Dataflow across Google Cloud projects. Select a project, filter jobs by name, ID, status or region, then inspect warning and error messages, Cloud Logging errors, job configuration, metrics and execution details. The app displays API errors per section so missing permissions or unavailable diagnostics do not hide other data. Error messages and logs are evidence to investigate; they do not always establish the root cause.

```mermaid
flowchart LR
    U[Developer browser] -->|HTTPS| A[Python web app and static UI]
    A -->|Application Default Credentials| I[Local user credentials or attached service account]
    A --> P[Resource Manager API: project discovery]
    A --> D[Dataflow API: jobs, messages, metrics, execution details]
    A --> L[Cloud Logging API: error entries]
    I -. authorizes .-> P
    I -. authorizes .-> D
    I -. authorizes .-> L
```

## Authentication and access

The backend uses [Application Default Credentials](https://cloud.google.com/docs/authentication/application-default-credentials). Locally run `gcloud auth application-default login`; `gcloud auth login` alone does not configure ADC. On Cloud Run, attach a user-managed service account to the service; the runtime automatically supplies credentials. The service account is the Google Cloud principal (there is no separate service-principal secret). Avoid service account keys. The identity used by the app is separate from the Dataflow worker service account.

Grant the app identity access in **each monitored project**, for example `roles/dataflow.viewer` and `roles/logging.viewer`. Private or restricted logs can need additional permissions. Project discovery requires permission to list projects at the appropriate resource hierarchy level; alternatively configure an explicit `PROJECT_IDS` allowlist, which avoids discovery. Enabling APIs and granting IAM roles require an administrator. Enable Dataflow and Cloud Logging APIs in monitored projects, and Cloud Resource Manager API in the relevant quota project when using discovery. See [Dataflow access control](https://cloud.google.com/dataflow/docs/concepts/access-control) and [Cloud Logging access control](https://cloud.google.com/logging/docs/access-control).

**Access boundary:** every browser user sees data available to the app identity. This application does not implement per-user authorization. Deploy it behind an authenticated, appropriately restricted access layer (for example Cloud Run IAM with an authenticated proxy or Identity-Aware Proxy where supported); do not make the service public. Job configuration and logs can contain sensitive information. Configure `PROJECT_IDS` to restrict the app to approved projects; an empty list allows all discoverable projects. Dataflow, Logging, and Resource Manager IAM still apply.

## Run locally

Requirements: Python 3.10+, Google Cloud CLI, and access to the target projects.

```bash
gcloud auth application-default login
# If required for quota/billing:
gcloud auth application-default set-quota-project YOUR_QUOTA_PROJECT
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
export APP_ENV=local
# Optional: limit the projects shown and accessed
export PROJECT_IDS=project-one,project-two
flask --app app.main run --port 8080
```

Open http://localhost:8080. Project discovery lists projects visible through Resource Manager, which can differ from the projects on which a user has access to individual resources. Use `PROJECT_IDS` if discovery does not list a project; it does not grant access. Click Refresh to reload jobs. Google API calls may incur standard charges.

## Configuration

`APP_ENV` selects `config/application-{APP_ENV}.yaml` (`local`, `nonprod`, or `prod`). `APP_CONFIG` can instead specify an absolute YAML file path. Environment variable `PROJECT_IDS`, when present, overrides `project_ids` with a comma-separated allowlist. The YAML also controls `project_cache_seconds`, `request_timeout_seconds`, and `max_pages`; pagination is bounded, and the UI reports when a result reaches the limit. Project discovery is cached per worker. Restart the service to pick up changed YAML or environment variables. Never store credentials in these files.

## Container and Cloud Run

Build one image and promote the same image digest between environments; use environment variables and separate service accounts for each environment.

```bash
docker build -t dataflow-explorer:local .
# Mount local ADC read-only, and pass its path into the container.
docker run --rm -p 8080:8080 \
  -v "$HOME/.config/gcloud/application_default_credentials.json:/tmp/adc.json:ro" \
  -e GOOGLE_APPLICATION_CREDENTIALS=/tmp/adc.json \
  -e PROJECT_IDS=project-one,project-two dataflow-explorer:local
```

The following example creates an identity and grants roles to one monitored project. Repeat role grants for each target project, and use distinct service accounts for nonprod and prod. Replace placeholders; the deploying user needs permissions to create the account, grant roles, and deploy Cloud Run.

```bash
export HOST_PROJECT=your-host-project
export TARGET_PROJECT=your-monitored-project
export REGION=us-central1
export SA=dataflow-explorer
export IMAGE=us-central1-docker.pkg.dev/$HOST_PROJECT/apps/dataflow-explorer:1

gcloud iam service-accounts create "$SA" --project "$HOST_PROJECT"
gcloud projects add-iam-policy-binding "$TARGET_PROJECT" --member="serviceAccount:$SA@$HOST_PROJECT.iam.gserviceaccount.com" --role=roles/dataflow.viewer
gcloud projects add-iam-policy-binding "$TARGET_PROJECT" --member="serviceAccount:$SA@$HOST_PROJECT.iam.gserviceaccount.com" --role=roles/logging.viewer
# Create the Artifact Registry repository and enable the required build/run APIs first.
gcloud builds submit --project "$HOST_PROJECT" --tag "$IMAGE"
gcloud run deploy dataflow-explorer --project "$HOST_PROJECT" --region "$REGION" \
  --image "$IMAGE" --service-account "$SA@$HOST_PROJECT.iam.gserviceaccount.com" \
  --set-env-vars "APP_ENV=nonprod,PROJECT_IDS=$TARGET_PROJECT" --no-allow-unauthenticated
```

For multiple project IDs in `gcloud --set-env-vars`, use an alternate delimiter (for example `^|^APP_ENV=prod|PROJECT_IDS=project-one,project-two`). Configure Cloud Run ingress and invoke permissions to match your access layer. Cloud Run IAM-protected services require authenticated requests; a plain browser navigation does not automatically supply a Cloud Run identity token. For a local authenticated tunnel, use `gcloud run services proxy dataflow-explorer --project "$HOST_PROJECT" --region "$REGION"` and open the URL it prints. See [Cloud Run authentication](https://cloud.google.com/run/docs/authenticating/overview).

## API coverage and limits

This app intentionally calls the read-only monitoring APIs: aggregated job list across regions, regional job details (`JOB_VIEW_ALL`), messages, metrics and job execution details, plus Cloud Logging entries. Raw responses are available in the detail panel. It does not launch, update, cancel, drain, or snapshot jobs, nor call template APIs. Execution details may be unavailable for some jobs; individual API failures are shown in the panel. Aggregated listing can report failed regions. Only warning-or-higher Dataflow messages and ERROR-or-higher logs are shown; logs may be excluded, routed elsewhere, expired, or inaccessible. The bounded page limit can truncate results. No automatic polling is performed.

Run tests with `python -m unittest discover -s tests`. `/healthz` is a process liveness endpoint and does not check Google credentials or API connectivity.
