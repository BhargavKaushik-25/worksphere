# WorkSphere — Left To Do Next

**Status:** MVP not complete  
**Last reviewed:** 2026-11-28

This is the active backlog tracker. Move an item here only if implementation is missing or evidence is not yet sufficient. When work is completed and validated, remove the item from this file and add the result to `02_Covered_Till_Now.md`.

## Priority 1 — Angular Frontend

**Goal:** Build the complete MVP web application.

- [ ] Initialize Angular 20 application and configuration under `frontend/`.
- [ ] Implement login and logout UI.
- [ ] Implement JWT-aware authentication state and route guards.
- [ ] Implement role-aware navigation and authorization UX.
- [ ] Implement dashboard and profile pages.
- [ ] Implement organization, department, and team views.
- [ ] Implement project list/detail/create/archive/member flows.
- [ ] Implement task list/detail/create/assignment/status/progress flows.
- [ ] Implement form validation and loading, empty, and error states.
- [ ] Implement responsive Angular Material layout.
- [ ] Add frontend unit and end-to-end tests.

Current evidence:

- `frontend/` is empty.
- Angular structure and dependencies are not initialized.

## Priority 2 — End-to-End MVP Workflow

**Goal:** Prove the complete business workflow across frontend, gateway, services, and database.

- [ ] Add cross-service integration tests.
- [ ] Add API contract tests.
- [ ] Add auth-to-user-to-project-to-task workflow tests.
- [ ] Add organization boundary and role authorization tests.
- [ ] Add end-to-end browser tests for the MVP workflow.
- [ ] Verify pagination, filtering, validation, and standard error responses.
- [ ] Verify the complete workflow documented in `docs/Planning/MVP_Scope.md`.

Current evidence:

- Auth, user, project, task, and gateway focused tests exist in their respective modules.
- `testing/` is empty.
- Frontend tests and a live auth-to-user-to-project-to-task/browser workflow are not present.
- The gateway protected-route integration test uses a downstream test server; real running services have not yet been verified together.

## Priority 3 — Docker and Local Operations

**Goal:** Make the MVP runnable locally as an integrated system.

- [ ] Add service Dockerfiles.
- [ ] Add an API gateway Docker configuration.
- [ ] Add Docker Compose for PostgreSQL and MVP services.
- [ ] Configure separate service-owned PostgreSQL databases/schemas.
- [ ] Add environment-variable configuration and secrets guidance.
- [ ] Add health checks and local startup scripts.
- [ ] Add structured logging verification.
- [ ] Document local startup and shutdown end to end.

Current evidence:

- `deployment/` and `infrastructure/` are empty.
- No Dockerfile or Docker Compose file was found at review time.

## Priority 4 — CI/CD and Quality Automation

**Goal:** Automate repeatable validation and protect the main branch.

- [ ] Create `.github/workflows/` build and test workflows.
- [ ] Run Maven modules and focused tests in CI.
- [ ] Run frontend build/lint/tests in CI when the Angular app exists.
- [ ] Add migration validation to CI.
- [ ] Add dependency and basic security checks.
- [ ] Add Docker Compose smoke validation.
- [ ] Add branch protection/status checks in GitHub if enabled.

Current evidence:

- `.github/workflows/` does not exist.
- CI workflow YAML is not present.

## Priority 5 — API and Documentation Synchronization

**Goal:** Keep executable contracts and repository documentation synchronized.

- [ ] Export or add final OpenAPI/Swagger contract artifacts for all services.
- [ ] Complete and maintain Postman collections with environment examples.
- [ ] Synchronize API/design docs with implemented endpoints and error contracts.
- [ ] Synchronize database docs with the final migration state.
- [ ] Update the project changelog and implementation-status documentation.
- [ ] Remove stale statements that no longer match code.

Current evidence:

- Documentation architecture and design files exist.
- Final executable contract coverage across the entire MVP is incomplete.
- `CHANGELOG.md` is empty at review time.

## Completion Standard

Do not mark an item complete merely because code was started or a TODO was added. Completion requires:

1. The implementation exists in source control.
2. Focused tests pass.
3. Relevant migration/build/integration validation passes.
4. No secrets or generated build artifacts are committed accidentally.
5. Scope and implementation documentation are updated.
6. The matching item is moved to `02_Covered_Till_Now.md` and removed from this file.

## Suggested Next Implementation Sequence

1. Initialize Angular and implement authentication and core layouts.
2. Add project/task frontend flows.
3. Add live cross-service integration and end-to-end tests for auth, organization boundaries, projects, and tasks.
4. Add Docker Compose and local operations.
5. Add CI workflows and migration/security checks.
6. Complete API/documentation synchronization and final MVP verification.
