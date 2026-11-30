# GCP Explorer code guide

This project is one deployable Spring Boot application. Its React UI, REST controllers, and service classes all run as parts of the same JAR or container. The word **service** below means a Spring service class, not a separately deployed microservice.

A typical request follows this path:

```mermaid
flowchart LR
    UI[React UI] --> C[Module controller]
    C --> S[Module service]
    S --> G[GoogleApi]
    G -->|Signed-in user's OAuth token| API[Google Cloud REST APIs]
```

Controllers handle HTTP routes and request validation. Services implement each module's Google API calls. `GoogleApi` uses a token provider to send those calls. The OAuth provider uses the signed-in user’s token; the local provider uses the developer’s Application Default Credentials. Google Cloud IAM remains responsible for deciding whether the user can access a resource.

## Java application files

The application entry point is in `src/main/java/com/example/gcpexplorer/`. The other classes are grouped by responsibility:

```text
com.example.gcpexplorer
├── ExplorerApplication.java
├── client/        # Google API transport and user credentials
├── config/        # Security and OAuth setup
├── controller/    # HTTP endpoints
├── exception/     # HTTP error handling
├── model/         # Request models
├── service/       # Project and module logic
└── util/          # Shared resource validation
```

File paths in the table are relative to `src/main/java/com/example/gcpexplorer/`.

| File | What it does and why it exists |
| --- | --- |
| `ExplorerApplication.java` | Starts Spring Boot and component scanning. It is the entry point for the executable JAR. |
| `config/LocalSecurityConfig.java` | Enables the unauthenticated local-only profile with CSRF protection. Local mode uses the developer’s ADC, so it must not be exposed to others. |
| `config/SecurityConfig.java` | Requires login for the UI and APIs, configures Google OAuth login, requests offline access, and enables CSRF protection. The health endpoint is public for liveness checks. |
| `config/OAuthConfig.java` | Configures the authorized-client manager used to obtain and refresh Google access tokens when available. |
| `client/GoogleAccessTokenProvider.java` | Defines the common token-provider interface used by the Google API client. |
| `client/LocalAccessTokenProvider.java` | Loads and refreshes the local developer’s Application Default Credentials for Google API calls. |
| `client/OAuthAccessTokenProvider.java` | Obtains and refreshes the signed-in user’s Google OAuth token in shared environments. |
| `client/GoogleApi.java` | Sends Google REST requests with the signed-in user's OAuth access token. It centralizes authentication so module services do not manage tokens. |
| `controller/ExplorerController.java` | Exposes shared `/api/session` and `/api/projects` endpoints. Session information and the CSRF token support the UI; project requests are delegated to `ProjectService`. |
| `service/ProjectService.java` | Lists discoverable active projects and checks project-level IAM permissions to determine which modules to show. It also reports permission-check errors and pagination limits. |
| `controller/DataflowController.java` | Defines Dataflow job-list, diagnostic, and maximum-worker-update endpoints and delegates them to the Dataflow service. |
| `service/DataflowService.java` | Calls Dataflow for jobs, details, messages, metrics, and execution details, and Cloud Logging for error logs. It keeps independent diagnostic failures visible, and checks job state and type before submitting a maximum-worker update. |
| `controller/SpannerController.java` | Defines endpoints for listing instances and databases and submitting a query. It validates the query request before delegation. |
| `service/SpannerService.java` | Lists Spanner instances, databases, tables and views and executes SQL in a read-only transaction. It opens and cleans up the temporary session and limits displayed results. |
| `controller/BigQueryController.java` | Defines endpoints to submit a query and retrieve a page of query results. |
| `service/BigQueryService.java` | Lists BigQuery datasets and tables and calls BigQuery to execute GoogleSQL and retrieve result pages, applying the configured row and bytes-billed limits. |
| `model/QueryRequest.java` | Defines the JSON fields accepted by both query endpoints and validates the SQL text. Each service uses only the fields relevant to it. |
| `util/ResourceNames.java` | Validates Google resource identifiers before they are put into URL paths and encodes query parameters. It centralizes this safety check for all services. |
| `exception/Errors.java` | Converts Google API and input-validation exceptions into JSON HTTP error responses that the UI can display. |

`src/test/java/com/example/gcpexplorer/service/ExplorerServicesTest.java` checks project filtering, invalid identifiers, cleanup of a Spanner session after a failed query, and BigQuery query limits. The service tests use mocked Google API calls and do not require a Google account. `src/test/java/com/example/gcpexplorer/ApplicationIntegrationTest.java` starts the Spring context and checks that the module routes, sign-in requirement, and health endpoint are registered after packaging changes.

## React frontend files

| File | What it does and why it exists |
| --- | --- |
| `frontend/index.html` | The HTML entry point containing the React root element and module script. Vite packages it into the application JAR. |
| `frontend/src/main.jsx` | Creates the React application. It loads the signed-in session and project list, renders the three module screens and Dataflow diagnostics drawer, browses tables, generates one-row SELECT statements, invokes backend endpoints, displays results and diagnostic errors, and downloads the displayed query rows as CSV. The CSRF token from the session is added to POST requests. |
| `frontend/src/style.css` | Defines the dashboard's typography, responsive layout, cards, forms, tables, alerts, and buttons. |
| `frontend/package.json` | Defines React and Vite dependencies and the frontend build command. |
| `frontend/package-lock.json` | Locks the frontend dependency graph so `npm ci` installs consistent versions. |
| `frontend/vite.config.js` | Directs Vite's production output to Spring Boot's `target/classes/static` directory, embedding the UI in the JAR. |

## Build and configuration files

| File | What it does and why it exists |
| --- | --- |
| `pom.xml` | Declares Java and Spring dependencies and orchestrates the Node installation, React build, tests, and executable JAR packaging. |
| `src/main/resources/application.yaml` | Defines OAuth client environment variables, HTTP/session settings, and query/discovery limits. |
| `src/main/resources/application-local.yaml` | Enables localhost-only ADC mode and local session cookie behavior. |
| `src/main/resources/application-nonprod.yaml` | Enables secure session cookies for an HTTPS nonproduction deployment. |
| `src/main/resources/application-prod.yaml` | Enables secure session cookies for an HTTPS production deployment. |
| `Dockerfile` | Builds the JAR in a Maven/JDK 21 stage and runs it as a non-root user in a JRE image. |
| `.dockerignore` | Keeps local dependencies, build outputs, Git metadata, and secrets out of the Docker build context. |
| `.gitignore` | Keeps generated dependencies, build outputs, local virtual environments, and `.env` files out of Git. |
| `README.md` | Explains functionality, limitations, Google OAuth and IAM setup, JAR execution, and Docker/Artifactory deployment. |

See the README for setup steps and important limitations, including project discovery coverage and the fact that CSV exports the rows currently displayed.
