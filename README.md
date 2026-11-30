# GCP Explorer

A single Spring Boot application (Java 21, Maven, Lombok) serving an embedded React UI. In the shared deployment users sign in with Google and use **their own Google identity and permissions**. The local profile instead uses the developer’s Application Default Credentials (ADC) without an OAuth client. Google access tokens stay on the backend; the browser never receives them.

```mermaid
flowchart LR
    U[Developer browser] -->|HTTPS session + CSRF| A[Spring Boot JAR / Docker container]
    A -->|Serves embedded React| U
    A <-->|OAuth 2.0 / OpenID Connect| G[Google sign-in]
    A -->|User access token| R[Cloud Resource Manager]
    A -->|User access token| D[Dataflow + Cloud Logging]
    A -->|User access token| S[Spanner]
    A -->|User access token| B[BigQuery]
```

For a file-by-file explanation of the backend, frontend, and build, see [CODE_GUIDE.md](CODE_GUIDE.md).

## Features and boundaries

- **Projects:** lists active projects discoverable by the signed-in user and checks project-level permissions for each module. A project is shown only if at least one checked permission is granted. Discovery is limited to `MAX_PROJECT_PAGES` pages, with a UI warning when reached. Resource Manager project visibility and project-level IAM checks do **not** capture every possible dataset- or database-only grant. A user with access only to a child resource, or without project discovery permission, can therefore have access that this picker cannot discover. Conditional policies can also affect the result. Google APIs enforce the actual permissions for every request; the picker is not an authorization boundary.
- **Dataflow:** paginated jobs across regions, filtering of loaded jobs, and a diagnostics drawer with details, warning/error messages, metrics, execution details, and error logs. For eligible running Streaming Engine jobs, users can submit a maximum-worker autoscaling limit after confirmation; IAM and Dataflow determine eligibility. This affects potential cost, does not immediately set the worker count, and cannot resize failed or batch jobs. Diagnostic sections can fail independently; their errors are displayed. Job messages and logs are diagnostic evidence, not a guaranteed root cause. The detail view shows the first 100 messages and error logs; consult Google Cloud for additional pages, excluded or routed logs, and more diagnostics.
- **Spanner:** select an instance and database, browse tables and views, generate a one-row SELECT, and execute SQL in a **read-only** transaction. The first 100 instances and databases are shown; a warning appears if more are available. The API may reject particularly large single-response query results; use a SQL `LIMIT` to keep results manageable. The app displays at most `MAX_QUERY_ROWS` rows and indicates truncation.
- **BigQuery:** browse datasets and tables, generate a one-row SELECT, run GoogleSQL in a selected location and view result pages. Queries can incur charges and can modify data when the signed-in user has permission; the app does not restrict statements to SELECT. `BIGQUERY_MAXIMUM_BYTES_BILLED` is sent as a query guardrail, subject to BigQuery's semantics. If a query is still running after the UI polling window, its job ID is displayed for investigation in Cloud Console; do not blindly resubmit it. BigQuery's job and dataset permissions apply.
- **CSV:** downloads the **currently displayed page** only. More rows are flagged, and BigQuery has a Next page button. Structured values are serialized as JSON; spreadsheet formula prefixes are escaped. CSV is created in the browser and is not stored by the app.

## Quick start: local mode without an OAuth client

This mode is for a developer running a private copy on their own machine. It uses the credentials already created with `gcloud auth application-default login` and makes Google API calls as that account. The UI does not ask you to sign in. Local mode is unauthenticated and binds to `127.0.0.1` by default; **never use it for a shared server, container deployment, or expose its port to other people**. Anyone who can reach the local app can use the developer's Google Cloud permissions, including running BigQuery statements.

Requirements: JDK 21 and Maven 3.9+ installed, plus the Google Cloud CLI and your project's IAM permissions.

```bash
gcloud auth application-default login
# Only if quota configuration is required:
# gcloud auth application-default set-quota-project YOUR_QUOTA_PROJECT
mvn clean package
java -jar target/gcp-explorer-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
```

Open http://localhost:8080. No `GOOGLE_CLIENT_ID` or `GOOGLE_CLIENT_SECRET` is needed in this mode. ADC follows Google's standard credential search order; if `GOOGLE_APPLICATION_CREDENTIALS` is set, it can take precedence over your gcloud login. Restart the app if you change local credentials. If your account is missing projects, check Resource Manager discovery and IAM permissions described below.

## Prerequisites and Google OAuth setup

1. Install JDK 21 and Maven 3.9+. Maven downloads the pinned Node.js version and builds the UI automatically. Docker is optional.
2. Create or select a Google Cloud project for the OAuth application. Configure the OAuth consent screen, audience, and test users as appropriate. Create a **Web application** OAuth client. Add `http://localhost:8080/login/oauth2/code/google` as an authorized redirect URI for local use; add the exact HTTPS URI for each deployed environment, such as `https://explorer.example.com/login/oauth2/code/google`.
3. The application requests OpenID profile/email plus the Google Cloud `cloud-platform` OAuth scope so users can access the APIs with their own grants. This broad scope can require consent-screen verification or organization administrator approval; OAuth consent does not grant IAM permissions. Configure the intended audience and follow your organization's OAuth policies. For external apps in testing, Google may limit test users and refresh-token lifetime. No Google client secret or user token belongs in Git.
4. Enable **Cloud Resource Manager**, **Dataflow**, **Cloud Logging**, **Cloud Spanner**, and **BigQuery** APIs in the relevant Google Cloud projects as required by your organization and service usage/quota setup. Users need the corresponding IAM permissions on target projects and resources. Examples include `roles/dataflow.viewer` and `roles/logging.viewer`; Spanner users need permissions to list instances/databases, create sessions, and read their database; Dataflow worker-limit updates need additional update permissions; BigQuery users need `bigquery.jobs.create` in the billing project and data permissions on queried datasets. Grant the least privilege needed; role examples are not substitutes for access review.
5. Export the OAuth client settings before starting:

```bash
export GOOGLE_CLIENT_ID='your-client-id.apps.googleusercontent.com'
export GOOGLE_CLIENT_SECRET='your-client-secret'
```

The login uses the authorization-code flow and requests offline access for refresh tokens. Google may not return another refresh token on repeated consent; if a session expires and refreshing is unavailable, sign in again. Protect deployed OAuth secrets using your platform's secret manager.

## Build and run the executable JAR

```bash
mvn clean verify
java -jar target/gcp-explorer-1.0.0-SNAPSHOT.jar
```

Open [http://localhost:8080](http://localhost:8080); unauthenticated requests redirect to Google sign-in. Spring Boot serves the React build from the same JAR and port. The Maven build downloads Node/npm, runs `npm ci`, builds React, runs tests, and creates the JAR. Swagger UI is at [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html) after login; OpenAPI JSON is at `/v3/api-docs`. API POSTs require the session's CSRF token from `GET /api/session` in the returned header; Swagger UI must be supplied that token for POST operations.

Configuration is in `src/main/resources/application.yaml` and can be overridden with environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | required | Environment-specific OAuth client credentials |
| `PORT` | `8080` | HTTP port |
| `SPRING_PROFILES_ACTIVE` | none | Use `local` for private ADC development, or `nonprod` / `prod` for OAuth |
| `MAX_PROJECT_PAGES` | `10` | Maximum Resource Manager project pages to inspect |
| `MAX_QUERY_ROWS` | `1000` | Maximum displayed rows per result page |
| `BIGQUERY_MAXIMUM_BYTES_BILLED` | `1000000000` | BigQuery query bytes-billed limit |

The built-in `local` profile enables unauthenticated, localhost-only ADC mode. The `nonprod` and `prod` profiles retain OAuth and enable secure session cookies. Activate the matching profile and override settings with external configuration using Spring Boot's standard configuration locations as needed. Use HTTPS and set `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` in deployed environments. Reverse proxies must be trusted and configured to sanitize forwarded headers; the application uses forwarded headers to construct OAuth redirect URLs.

## Docker and Artifactory

The multi-stage Dockerfile builds the same JAR and runs it as a non-root user. Build and test locally:

```bash
docker build -t gcp-explorer:1.0.0 .
docker run --rm -p 8080:8080 \
  -e GOOGLE_CLIENT_ID -e GOOGLE_CLIENT_SECRET \
  gcp-explorer:1.0.0
```

Replace the example registry, repository, and tag with your JFrog Artifactory Docker repository values. Authenticate using your organization's approved token flow; do not put credentials into a Dockerfile or commit them.

```bash
export REGISTRY=your-company.jfrog.io
export IMAGE="$REGISTRY/docker-local/gcp-explorer:1.0.0"
docker login "$REGISTRY"
docker tag gcp-explorer:1.0.0 "$IMAGE"
docker push "$IMAGE"
# On a host with registry access:
docker pull "$IMAGE"
docker run -d --name gcp-explorer -p 8080:8080 \
  -e GOOGLE_CLIENT_ID -e GOOGLE_CLIENT_SECRET \
  -e SPRING_PROFILES_ACTIVE=prod -e SERVER_SERVLET_SESSION_COOKIE_SECURE=true "$IMAGE"
```

The last command assumes TLS terminates at a trusted HTTPS proxy. For Cloud Run or Kubernetes, configure the same image, secret-backed environment variables, port 8080, an HTTPS hostname and its exact OAuth redirect URI. `/actuator/health` is an unauthenticated liveness endpoint, not a check of Google API access. The default HTTP session and authorized clients are in memory: restarting or routing a user to another replica signs the user out. Use one instance or add a secure shared session store and appropriate session affinity before scaling. Only trust forwarded headers from your own ingress, protect session cookies, and limit access according to your organization’s security requirements.

## API notes

The `/api` routes require Google sign-in and use the current user's OAuth authorization. They cover project discovery and permission tests, Dataflow aggregated job list and job diagnostics, Spanner instance/database listing and read-only query execution, and BigQuery query submission/result pages. They are intentionally not a general-purpose proxy for all Google APIs. Consult [Dataflow API](https://cloud.google.com/dataflow/docs/reference/rest), [Spanner executeSql](https://cloud.google.com/spanner/docs/reference/rest/v1/projects.instances.databases.sessions/executeSql), and [BigQuery jobs.query](https://cloud.google.com/bigquery/docs/reference/rest/v2/jobs/query) for behavior and IAM requirements.
