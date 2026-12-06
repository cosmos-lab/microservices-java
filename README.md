# user-api

User management REST API: Spring Boot 3.5, Java 21, Spring Data JPA/Hibernate, Flyway, Spring Security with JWT access tokens and rotating refresh tokens.

> **Status: written but not yet compiled.** The environment this project was generated in could not reach Maven Central, so `mvn verify` has never been run. Everything was syntax-checked and reviewed by hand, but expect to fix the odd compile/test issue on first build. See [First run checklist](#first-run-checklist).

## Endpoints

| Method | Path | Who | Purpose |
|---|---|---|---|
| POST | `/auth/sign` | public | `{username, password}` -> access token + refresh token |
| POST | `/auth/token` | public | `{refreshToken}` -> new access token (+ rotated refresh token) |
| POST | `/user` | ADMIN | add user (201 + `Location`) |
| GET | `/user/{id}` | ADMIN or that user | get user |
| GET | `/user?q=&page=&size=&sort=` | ADMIN | list / search users (paginated) |
| PUT | `/user/{id}` | ADMIN or that user | update (all fields optional; `roles`/`enabled` admin only) |
| DELETE | `/user/{id}` | ADMIN | delete user (204) |

Every `/user` call requires `Authorization: Bearer <access token>`; the token's signature, issuer, expiry and type are verified on each request. Errors are RFC 7807 `application/problem+json`.

Also: `/actuator/health`, and Swagger UI at `/swagger-ui.html` (only enabled in the `dev` and `local` profiles, or with `SWAGGER_ENABLED=true`).

## Run it

Prerequisites: JDK 21, Maven 3.9+ (and Docker for Postgres). No Maven wrapper is included; run `mvn wrapper:wrapper` once if you want one.

**Zero setup (in-memory H2):**
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

**PostgreSQL:**
```bash
docker compose up -d postgres
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

The `dev` and `local` profiles seed an admin user: **`admin` / `Admin@12345`** and use a known JWT secret. Never use those profiles outside your machine.

## Try it

```bash
# 1. sign in
curl -s localhost:8080/auth/sign -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin@12345"}'
# -> {"tokenType":"Bearer","accessToken":"...","expiresIn":900,"refreshToken":"...","refreshExpiresIn":604799}

ACCESS=<accessToken from above>
REFRESH=<refreshToken from above>

# 2. create a user
curl -s localhost:8080/user -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' \
  -d '{"username":"alice","email":"alice@example.com","password":"Str0ng!Passw0rd"}'

# 3. list / get / update / delete
curl -s "localhost:8080/user?q=ali&size=10&sort=username,asc" -H "Authorization: Bearer $ACCESS"
curl -s localhost:8080/user/2 -H "Authorization: Bearer $ACCESS"
curl -s -X PUT localhost:8080/user/2 -H "Authorization: Bearer $ACCESS" -H 'Content-Type: application/json' \
  -d '{"email":"alice@corp.example"}'
curl -s -X DELETE localhost:8080/user/2 -H "Authorization: Bearer $ACCESS"

# 4. access token expired? trade the refresh token for a new pair
curl -s localhost:8080/auth/token -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$REFRESH\"}"
```

## How the tokens work

- **Access token**: JWT (HS256), 15 minutes, claims `sub`, `uid`, `roles`, `typ=access`, `iss`, `exp`. Stateless: verified by signature only, so a role change or user deletion takes effect when the token expires or is renewed.
- **Refresh token**: 256-bit random opaque string, 7 days. Only its SHA-256 hash is stored (`refresh_tokens`), so a database leak does not leak usable tokens.
- **Rotation**: `/auth/token` revokes the presented refresh token and returns a new one. **Replaying an already-used refresh token revokes all of that user's refresh tokens** (assumes theft). Clients must always store the newest refresh token.
- Changing a user's password or disabling the account revokes their refresh tokens. Unused expired tokens are purged nightly.
- Bad password, unknown user and disabled account all return the same `401`.

## Configuration

| Variable | Used by | Meaning |
|---|---|---|
| `JWT_SECRET` | default profile | Base64, >= 32 bytes. `openssl rand -base64 48` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | default profile | JDBC settings (`dev` defaults to the docker-compose Postgres) |
| `SWAGGER_ENABLED` | default profile | `true` to expose Swagger UI / OpenAPI JSON |

Token lifetimes: `app.jwt.access-token-ttl` / `app.jwt.refresh-token-ttl` in `application.yml`.

Production (default profile) example:
```bash
export JWT_SECRET=$(openssl rand -base64 48)
export DB_URL=jdbc:postgresql://db-host:5432/userapi DB_USERNAME=... DB_PASSWORD=...
java -jar target/user-api-0.1.0-SNAPSHOT.jar
```
The production profile does **not** load `db/seed`, so there is no admin user. Create the first one with SQL (BCrypt hash plus a `user_roles` row) or temporarily run with `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/seed` and change that password immediately.

## Tests

```bash
mvn verify
```
- `AuthControllerTest`, `UserControllerTest`: full-stack MockMvc tests on H2 covering sign-in, refresh rotation and replay detection, token forgery/expiry, admin CRUD, per-user authorization, validation and pagination.
- `JwtServiceTest`: unit tests for the token logic.
- `ArchitectureTest` (ArchUnit): controllers never touch repositories or entities, `security` and `user` packages stay independent of `auth`, no field injection.
- `PostgresIntegrationTest` (Testcontainers): migrations + schema validation + sign-in on real PostgreSQL. Skipped automatically if Docker is not available.

## Static analysis and quality gates

| Tool | How to run | Notes |
|---|---|---|
| JaCoCo | automatic with `mvn verify` | report in `target/site/jacoco` |
| SpotBugs + FindSecBugs | `mvn verify -Pquality` | fails the build on findings >= Medium; exclusions in `config/spotbugs` |
| Checkstyle | `mvn verify -Pquality` | fails only on `error` rules (imports, braces, equals/hashCode); the rest are warnings |
| PMD | `mvn verify -Pquality` | report-only; set `failOnViolation` to `true` in `pom.xml` once clean |
| Spotless (google-java-format) | `mvn spotless:apply` once, then `mvn spotless:check` in CI | run `apply` before the first CI run, the code is not pre-formatted |
| SonarQube | `mvn verify sonar:sonar -Dsonar.token=<token>` | local server: `docker compose --profile quality up -d sonarqube` (http://localhost:9000, on Linux you may need `sysctl -w vm.max_map_count=524288`); coverage is read from JaCoCo. Use SonarCloud via `-Dsonar.host.url=https://sonarcloud.io -Dsonar.organization=...` |
| OWASP Dependency-Check | `NVD_API_KEY=... mvn verify -Psecurity -DskipTests` | fails on CVSS >= 7; get a free NVD API key or the first download is very slow |
| Error Prone + NullAway | `mvn clean verify -Perrorprone` | opt-in compile-time bug/null checking; needs `.mvn/jvm.config` (included) |
| MapStruct strictness | always on | an unmapped DTO field fails compilation |

CI is in `.github/workflows/ci.yml` (format check, `verify -Pquality`, optional Sonar and Dependency-Check when secrets exist).

Plugin and library versions in `pom.xml` were chosen from memory of recent releases; run `mvn versions:display-plugin-updates versions:display-dependency-updates` and bump (Spring Boot to the latest 3.5.x patch at minimum).

## First run checklist

1. `mvn clean verify`, then fix anything that doesn't compile or pass (most likely spots: library version numbers in `pom.xml`, Hibernate schema validation messages, test assertions).
2. `mvn spotless:apply`.
3. `mvn verify -Pquality`: review SpotBugs/PMD findings and tune `config/` rules.
4. `mvn clean verify -Perrorprone` if you want NullAway.

## Layout

```
com.example.userapi
├── auth/      sign-in, refresh-token rotation, UserDetailsService
├── user/      User entity, repository, service, controller, DTOs, MapStruct mapper, metamodel-based search
├── security/  JWT creation/verification, request filter, 401/403 handlers
├── config/    Spring Security + OpenAPI configuration
└── common/    exceptions, global problem+json handler, page wrapper
```
Design decisions worth knowing: DTOs are records and the entity never leaves the service layer; passwords are BCrypt; usernames and emails are stored lower-case; sorting is limited to a whitelist of columns; `spring.jpa.open-in-view=false` and Flyway owns the schema (`ddl-auto=validate`). Lombok is intentionally not used (records + plain classes).

## Not included (typical next steps)

Rate limiting / account lockout on `/auth/sign`, a logout endpoint (revoke the refresh token), CORS configuration, email verification and password reset, audit logging, Dockerfile / Kubernetes manifests, asymmetric (RS256/ES256) signing if other services must verify tokens without sharing the secret.
