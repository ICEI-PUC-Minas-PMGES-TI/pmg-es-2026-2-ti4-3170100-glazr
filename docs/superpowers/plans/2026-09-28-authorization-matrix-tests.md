# Authorization Matrix Tests Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add an executable authorization contract covering every Glazr API endpoint for anonymous, authenticated-but-unauthorized, and minimally authorized callers.

**Architecture:** Add one PostgreSQL-backed Spring Boot integration test dedicated to authorization. A declarative endpoint matrix drives all security assertions and is compared with Spring MVC's registered `/api/v1` mappings so new controller endpoints cannot silently remain uncovered; the filter-based logout endpoint is represented explicitly.

**Tech Stack:** Java 21, Spring Boot, Spring Security, MockMvc, JUnit 5 parameterized tests, AssertJ, Testcontainers PostgreSQL.

**Spec:** User request in the current task: systematically test each endpoint with anonymous, unauthorized, and authorized users.

## Global Constraints

- Do not change production authorization rules.
- Exercise the real Spring Security filter chain, method security, JPA mappings, and PostgreSQL schema.
- Supply CSRF for mutable requests so CSRF failures do not mask authentication or authorization behavior.
- Authorized callers receive only the authority set required by the endpoint; composite rules are tested one missing authority at a time.
- Do not push commits.

## Review Focus

- A newly added controller endpoint must fail the coverage guard until classified in the matrix.
- Anonymous requests to protected endpoints must receive `AUTHENTICATION_REQUIRED`, not a CSRF response.
- A caller missing any required authority must receive `ACCESS_DENIED`.
- A caller with the exact required authorities must pass the security boundary even when the domain returns a validation or not-found response.
- Public and authentication-only endpoints must not be accidentally converted into permission-protected endpoints.

---

### Task 1: Declarative endpoint inventory and coverage guard

**Files:**
- Create: `Codigo/backend/src/test/java/com/glazr/integration/AuthorizationMatrixIntegrationTest.java`

**Interfaces:**
- Consumes: Spring MVC `RequestMappingHandlerMapping` and the application's existing endpoint mappings.
- Produces: an immutable endpoint matrix and a test asserting exact coverage of all application `/api/v1` controller mappings.

- [x] **Step 1: Add the integration-test skeleton and an intentionally incomplete matrix**

Create the matrix record, access classification, request factory, Testcontainers configuration, and mapping introspection test.

- [x] **Step 2: Run the coverage test and verify it fails**

Run: `.\mvnw.cmd -B "-Dit.test=AuthorizationMatrixIntegrationTest#matrixCoversEveryApiControllerEndpoint" verify`

Expected: FAIL listing controller mappings absent from the incomplete matrix.

- [x] **Step 3: Complete the endpoint matrix**

Classify all 46 controller endpoints plus `/api/v1/auth/logout`; include a second scenario for conditional access-profile assignment on user update.

- [x] **Step 4: Run the coverage test and verify it passes**

Run the same Maven command. Expected: PASS.

### Task 2: Authentication and permission matrix

**Files:**
- Modify: `Codigo/backend/src/test/java/com/glazr/integration/AuthorizationMatrixIntegrationTest.java`

**Interfaces:**
- Consumes: endpoint matrix from Task 1 and real database-backed users/access profiles.
- Produces: parameterized anonymous, missing-authority, and exact-authority authorization tests.

- [x] **Step 1: Add anonymous-request assertions**

Protected routes must return HTTP 401 with `AUTHENTICATION_REQUIRED`; public routes must not return a security-boundary error.

- [x] **Step 2: Add authenticated authorization assertions**

Permission-protected routes must return HTTP 403 with `ACCESS_DENIED` when any required authority is absent. Public and authentication-only routes must cross the security boundary.

- [x] **Step 3: Add minimally authorized assertions**

Persist active test users with profiles containing exactly each scenario's authorities and assert that the request does not return an authentication, authorization, or CSRF error.

- [x] **Step 4: Perform mutation checks**

Temporarily remove one matrix entry and verify the coverage guard fails. Temporarily change one production `@PreAuthorize` authority and verify the exact-authority test fails with 403. Restore both mutations before continuing.

- [x] **Step 5: Run the focused integration class**

Run: `.\mvnw.cmd -B "-Dit.test=AuthorizationMatrixIntegrationTest" verify`

Expected: all authorization-matrix tests pass.

### Task 3: Full verification and commits

**Files:**
- Verify all modified files from Tasks 1 and 2.

**Interfaces:**
- Consumes: completed authorization test suite.
- Produces: verified commits without pushing.

- [x] **Step 1: Run the complete backend suite**

Run: `.\mvnw.cmd -B verify`

Expected: all unit and integration tests pass with zero failures and errors.

- [x] **Step 2: Review scope and secrets**

Run `git diff --check`, inspect the complete diff, and confirm that only the plan and authorization tests changed.

- [x] **Step 3: Commit contextually**

Commit the plan separately from the executable tests so documentation and implementation remain independently reviewable. Do not push.
