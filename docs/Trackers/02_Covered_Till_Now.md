# WorkSphere — Covered Till Now

**Status:** Current implementation baseline  
**Last reviewed:** 2026-11-28

This file records implementation or repository work confirmed by source code and committed git history. A planning document alone is not counted as implemented.

## 1. Repository and Backend Foundation

### Confirmed complete

- Maven multi-module Spring Boot backend exists.
- Java 21 and Spring Boot 3 are used by the backend modules.
- Shared backend module is implemented.
- Auth, user, project, and task Maven modules exist.
- The notification-service module exists only as a placeholder.
- Git branch `main` tracks `origin/main`, and the working tree was clean at review time.

Key evidence:

- `backend/pom.xml`
- `backend/shared/`
- `backend/auth-service/pom.xml`
- `backend/user-service/pom.xml`
- `backend/project-service/pom.xml`
- `backend/task-service/pom.xml`
- `backend/notification-service/`

## 2. Shared Backend Foundation

The shared module provides common API models, error handling, correlation IDs, and shared web configuration.

Key evidence:

- `backend/shared/src/main/java/com/nexoralabs/worksphere/shared/api/ApiResponse.java`
- `backend/shared/src/main/java/com/nexoralabs/worksphere/shared/api/ApiErrorResponse.java`
- `backend/shared/src/main/java/com/nexoralabs/worksphere/shared/web/GlobalExceptionHandler.java`
- `backend/shared/src/main/java/com/nexoralabs/worksphere/shared/web/CorrelationIdFilter.java`
- `backend/shared/src/main/java/com/nexoralabs/worksphere/shared/config/SharedWebAutoConfiguration.java`

## 3. Authentication Service

Confirmed source implementation covers:

- Login and invalid-credential handling
- BCrypt password encoding
- JWT access-token creation
- Refresh-token storage and rotation
- Logout and token revocation
- Account lockout and inactive-account checks
- Successful/failed authentication-event auditing
- Protected `/me` endpoint
- Bearer authentication
- JSON 401/403 handling
- Swagger/OpenAPI configuration

Key evidence:

- `backend/auth-service/src/main/java/com/nexoralabs/worksphere/auth/service/AuthService.java`
- `backend/auth-service/src/main/java/com/nexoralabs/worksphere/auth/api/AuthController.java`
- `backend/auth-service/src/main/java/com/nexoralabs/worksphere/auth/security/JwtService.java`
- `backend/auth-service/src/main/java/com/nexoralabs/worksphere/auth/security/JwtAuthenticationFilter.java`
- `backend/auth-service/src/main/java/com/nexoralabs/worksphere/auth/config/SecurityConfig.java`

Focused tests exist under:

- `backend/auth-service/src/test/`

## 4. User and Organization Service

Confirmed source implementation covers:

- Organization creation
- Employee creation
- Employee profile retrieval and update
- Employee search
- Department creation
- Team creation
- Department and team assignment
- Duplicate identity checks
- Cross-organization boundary checks

Key evidence:

- `backend/user-service/src/main/java/com/nexoralabs/worksphere/user/api/UserOrganizationController.java`
- `backend/user-service/src/main/java/com/nexoralabs/worksphere/user/service/UserOrganizationService.java`
- `backend/user-service/src/main/java/com/nexoralabs/worksphere/user/domain/`
- `backend/user-service/src/main/java/com/nexoralabs/worksphere/user/repository/`
- `backend/user-service/src/test/java/com/nexoralabs/worksphere/user/service/UserOrganizationServiceTest.java`

## 5. Project Service

Confirmed source implementation covers:

- Project creation and retrieval
- Project listing and filtering
- Manager assignment
- Member assignment
- Status updates
- Archive behavior
- Date validation
- Role, organization, and duplicate-key boundaries

Key evidence:

- `backend/project-service/src/main/java/com/nexoralabs/worksphere/project/api/ProjectController.java`
- `backend/project-service/src/main/java/com/nexoralabs/worksphere/project/service/ProjectService.java`
- `backend/project-service/src/main/java/com/nexoralabs/worksphere/project/domain/`
- `backend/project-service/src/main/java/com/nexoralabs/worksphere/project/repository/`
- `backend/project-service/src/test/java/com/nexoralabs/worksphere/project/service/ProjectServiceTest.java`

## 6. Database Foundations

Confirmed Flyway migration files exist for auth, user, project, and task services:

- `database/auth-service/db/migration/V1__create_auth_foundation.sql`
- `database/user-service/db/migration/V1__create_user_organization_foundation.sql`
- `database/project-service/db/migration/V1__create_project_foundation.sql`
- `database/task-service/db/migration/V1__create_task_foundation.sql`

The migrations use PostgreSQL UUIDs, indexes, constraints, audit columns, soft-deletion fields, and service-local relationships. Auth, user, project, and task application resources now contain database configuration, and the task service packages and runs its migration.

## 7. Task Service Core Implementation

The Task Service now has task persistence, APIs, authorization checks, project/employee lookups through their owning service APIs, and task history.

Confirmed behavior:

- Creates tasks within an existing project, deriving the organization from the Project Service response.
- Supports one assignee per task, validates active status and same-organization membership through the User Service API, and forwards the caller authorization header.
- Supports priorities `LOW`, `MEDIUM`, `HIGH`, and `CRITICAL`.
- Supports statuses `TO_DO`, `IN_PROGRESS`, `BLOCKED`, and `COMPLETED`.
- Provides paginated task search/filtering by project, assignee, priority, status, and text; task detail and history endpoints are also present.
- Allows task managers to create, assign, and edit tasks; assigned employees can update their task progress/status; project managers retain project-scoped access.
- Requires progress to reach 100 before completion and rejects invalid task dates.
- Records creation, edits, assignment, status, priority, and progress changes as append-only history rows.
- Uses only task-service-owned tables; project and employee data are resolved through APIs, not cross-service database access.
- Consumes an authenticated UUID principal and roles; gateway JWT validation is implemented, but backend service JWT-to-Authentication context integration remains pending.

Key evidence:

- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/api/TaskController.java`
- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/service/TaskService.java`
- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/service/ProjectServiceClient.java`
- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/service/UserServiceClient.java`
- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/domain/Task.java`
- `backend/task-service/src/main/java/com/nexoralabs/worksphere/task/domain/TaskHistory.java`
- `backend/task-service/src/test/java/com/nexoralabs/worksphere/task/service/TaskServiceTest.java`
- `backend/task-service/src/test/java/com/nexoralabs/worksphere/task/service/TaskServicePostgresIntegrationTest.java`

Validation on 2026-11-28:

- `mvn -f backend/pom.xml -pl task-service -am package` passed; all 7 focused task tests passed.
- `mvn -f backend/pom.xml test` passed; all 23 backend tests passed across auth, user, project, and task services.
- The packaged JAR contains `db/migration/V1__create_task_foundation.sql`.
- An isolated PostgreSQL 17 startup applied Flyway V1 and passed Hibernate schema/repository validation. The disposable database was removed after the check.
- `mvn -f backend/pom.xml -pl task-service -am test` passed against a fresh PostgreSQL 17 database: all 6 integration tests and 7 unit tests passed. Integration coverage verifies task creation/update/assignment persistence, JSONB history reload, and database checks for progress, dates, and history foreign keys.
- The PostgreSQL integration class is enabled when `TASK_DB_URL` is a PostgreSQL JDBC URL; without it, those six tests are skipped and unit tests still run.

Still pending: end-to-end authentication through business services, which do not yet consume the forwarded JWT into the `Authentication` context expected by their controllers.

## 8. API Gateway

The reactive Spring Cloud Gateway is registered as `backend/api-gateway/` and listens on port 8080 by default.

Verified routes and default targets:

- Auth: `/api/v1/auth/login`, `/refresh-token`, `/logout`, `/me` to auth-service on port 8081; GET/POST only.
- User: implemented organization, employee, department, and team controller paths under `/api/v1/organizations/**`, `/api/v1/employees/**`, and `/api/v1/departments/**` to user-service on port 8082; GET/POST/PATCH only.
- Project: implemented project collection, detail, status, manager, and members paths under `/api/v1/projects/**` to project-service on port 8083; GET/POST/PATCH only.
- Task: implemented task collection, detail, update, assignment, status, progress, and history paths under `/api/v1/tasks/**` to task-service on port 8084; GET/POST/PUT/PATCH only.

Gateway boundary behavior:

- Validates the HMAC JWT signature, expiration, UUID subject, and role claim using `AUTH_JWT_SECRET`; forwards the original bearer token unchanged.
- Allows only auth login, refresh, logout, and gateway health probes without a bearer token.
- Preserves valid UUID `X-Correlation-Id` values or replaces malformed/missing values; returns the ID on responses.
- Uses configurable CORS origins (default `http://localhost:4200`), permits only methods used by verified APIs, and exposes the correlation header.
- Uses configurable 2-second connect and 5-second response timeouts by default; emits safe 401/503/504/502 JSON errors for gateway-boundary and upstream transport failures.
- Rate limiting is intentionally not configured; approval remains a product/operations decision.

Configuration uses `API_GATEWAY_PORT`, `AUTH_SERVICE_URI`, `USER_SERVICE_URI`, `PROJECT_SERVICE_URI`, `TASK_SERVICE_URI`, `AUTH_JWT_SECRET`, `GATEWAY_CORS_ALLOWED_ORIGINS`, `GATEWAY_CONNECT_TIMEOUT_MS`, and `GATEWAY_RESPONSE_TIMEOUT`.

Evidence and validation:

- `backend/api-gateway/src/main/java/com/nexoralabs/worksphere/gateway/config/GatewayRoutes.java`
- `backend/api-gateway/src/main/java/com/nexoralabs/worksphere/gateway/security/JwtTokenValidator.java`
- `backend/api-gateway/src/main/java/com/nexoralabs/worksphere/gateway/web/GatewayBoundaryFilter.java`
- `backend/api-gateway/src/test/java/com/nexoralabs/worksphere/gateway/config/GatewayRoutesTest.java`
- `mvn -f backend/pom.xml -pl api-gateway -am test` passed; all 12 gateway tests passed.
- `mvn -f backend/pom.xml package` passed for all backend modules, including the gateway.

Integration risk: auth-service issues tokens, but user/project/task services currently have no JWT filter or documented trusted identity-header contract. The gateway therefore validates and forwards credentials, but protected backend calls still need service-side JWT context handling before end-to-end authentication can be claimed. Auth login tokens currently have subject/roles but no organization claim; organization-scoped service authorization needs a coordinated claim/context design.

## 9. Repository Milestones

Representative commits confirmed in local history:

- `471a9c4` — authentication implementation
- `1190624` — authentication database and JWT verification
- `60aa9e8` — MVP database migrations
- `2c0cfac` — shared backend foundation
- `0d2ea2a` — user organization foundation
- `0a56bd2` — project management foundation

## 10. Documentation Baseline

Project charter, vision, requirements, architecture, database/API/design, deployment, testing, quality, and planning documentation is present under `docs/`. This counts as project/specification coverage, not implementation coverage.

## 11. Items Not Yet Confirmed by this Tracker

The presence of source folders or documentation does not prove feature completion. Pending or unverified areas must remain in `03_Left_To_Do_Next.md` until source code, tests, and validation confirm completion.

## 12. Maintenance Rule

Whenever a task is implemented and validated:

1. Update `02_Covered_Till_Now.md` with the exact feature, source/test files, commit or validation result, and date.
2. Remove or convert the matching item in `03_Left_To_Do_Next.md` from pending to completed.
3. Recheck `01_What_We_Are_Building.md` only if scope, role, architecture, or acceptance criteria changed.
4. Commit and push the tracked implementation and tracker updates together whenever repository policy requires it.
