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

The migrations use PostgreSQL UUIDs, indexes, constraints, audit columns, soft-deletion fields, and service-local relationships. Auth, user, and project application resources also contain database configuration. The task migration is database work, not task runtime implementation.

## 7. Repository Milestones

Representative commits confirmed in local history:

- `471a9c4` — authentication implementation
- `1190624` — authentication database and JWT verification
- `60aa9e8` — MVP database migrations
- `2c0cfac` — shared backend foundation
- `0d2ea2a` — user organization foundation
- `0a56bd2` — project management foundation

## 8. Documentation Baseline

Project charter, vision, requirements, architecture, database/API/design, deployment, testing, quality, and planning documentation is present under `docs/`. This counts as project/specification coverage, not implementation coverage.

## 9. Items Not Yet Confirmed by this Tracker

The presence of source folders or documentation does not prove feature completion. Pending or unverified areas must remain in `03_Left_To_Do_Next.md` until source code, tests, and validation confirm completion.

## Maintenance Rule

Whenever a task is implemented and validated:

1. Update `02_Covered_Till_Now.md` with the exact feature, source/test files, commit or validation result, and date.
2. Remove or convert the matching item in `03_Left_To_Do_Next.md` from pending to completed.
3. Recheck `01_What_We_Are_Building.md` only if scope, role, architecture, or acceptance criteria changed.
4. Commit and push the tracked implementation and tracker updates together whenever repository policy requires it.
