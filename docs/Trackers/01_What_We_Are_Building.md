# WorkSphere — What We Are Building

**Status:** MVP in development  
**Last reviewed:** 2026-11-28

## Product Definition

WorkSphere is a modern enterprise SaaS workplace-management web platform for organizations, developed under Nexora Labs. It centralizes organization structure and the core work lifecycle: users authenticate, managers create projects and assign work, and employees update progress.

The MVP is a focused subset of the broader WorkSphere vision. It is not currently treated as a multi-tenant SaaS platform and must not be confused with the deferred Version 1 capabilities.

## MVP Users

- **Organization Admin:** manages the organization, users, employees, departments, teams, and roles.
- **Manager:** creates projects, assigns work and members, monitors progress, and archives projects.
- **Employee:** views assigned work and updates task progress.

## MVP User Workflow

```text
Organization Admin logs in
  -> creates organization structure
  -> creates employees and assigns roles
  -> creates departments and teams
Manager logs in
  -> creates a project
  -> assigns a project manager and employees
  -> creates tasks and assigns employees
Employee logs in
  -> views assigned work
  -> updates task status and progress
Manager views project and task status
```

This workflow must operate through the Angular frontend, REST APIs/API gateway, Spring services, PostgreSQL databases, and Docker Compose local environment.

## MVP Functional Areas

### Authentication and Access

- Login and logout
- Secure password hashing
- JWT access and refresh authentication
- Protected API endpoints
- Active/inactive account handling
- Basic password validation
- Basic authentication-event logging
- Role-based authorization

### Organization and User Management

- Organization creation and boundaries
- User and employee profiles
- Organization Admin, Manager, and Employee roles
- Department and team creation
- Employee-to-department/team assignment
- Permitted profile updates and employee search

### Project Management

- Project creation, retrieval, listing, and filtering
- Project manager and employee membership
- Start/end dates
- Planned, Active, Completed, and Archived lifecycle statuses
- Archive behavior

### Task Management

- Task creation within projects
- Assignment to active employees
- Low, Medium, High, and Critical priorities
- To Do, In Progress, Blocked, and Completed statuses
- Progress updates
- Filtering and task history
- Project/assignee and authorization boundaries

### Frontend Application

- Login page
- Authenticated application layout
- Dashboard and profile pages
- Organization, department, and team views
- Project list/detail views
- Task list/detail views
- Route guards and role-aware navigation
- Validation, loading, empty, and error states
- Responsive layout

## MVP Technical Architecture

- Java 21
- Spring Boot 3
- Maven multi-module backend
- Spring Security, Spring Data JPA, and Spring Validation
- PostgreSQL with Flyway-managed service-owned databases/migrations
- REST JSON APIs under `/api/v1/{resource}`
- JWT authorization and consistent HTTP/error responses
- Angular 20, TypeScript, SCSS, Angular Material, and Angular Router
- API Gateway for routing and authentication forwarding
- Docker Compose for local operation
- Structured logging and health checks
- Unit, integration, contract, and end-to-end verification
- CI build/test/security workflows

## Explicitly Deferred from the MVP

- Leave management
- Attendance management
- Document storage and sharing
- Advanced notifications
- Reporting and analytics
- External integrations
- AI assistant
- Real-time chat
- Mobile applications
- Payroll, recruitment, and performance management
- Workflow automation
- Multi-tenant SaaS behavior
- Full audit/compliance microservice
- Kubernetes production deployment

Basic security and authentication auditing remain in scope.

## Source of Truth

The primary scope documents are:

- `docs/Planning/MVP_Scope.md`
- `docs/Requirements/02_Business_Requirements.md`
- `docs/Requirements/03_Functional_Requirements.md`
- `docs/Architecture/05_System_Architecture.md`
- `docs/Design/08_API_Design.md`
- `docs/Design/07_Database_Design.md`

This tracker describes scope. For implementation reality, use `02_Covered_Till_Now.md` and `03_Left_To_Do_Next.md` together.
