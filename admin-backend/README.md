# Admin Backend

## Technology Stack

- Java 25 and Maven
- Spring Boot: Web MVC, Data JPA, Security, OAuth2 resource server, and Actuator
- PostgreSQL and Flyway for persistence and database migrations
- Spotless, PMD, SpotBugs, and Find Security Bugs for code quality
- Spring Boot Test, Testcontainers, ArchUnit, and JaCoCo for testing and coverage

## Local Development

The conventional local port is `8086`; deployed configuration is authoritative.

## OpenAPI Specification

The backend controllers and DTOs are the upstream source of truth for the admin API. Document
endpoints with Javadoc, using OpenAPI annotations for additional metadata where needed.
Springdoc generates the admin API specification from the running application. Do not edit the
generated specification manually; regenerate it from the backend sources instead.

To regenerate `api-spec/admin-backend.yaml`, start the backend with the `local` profile and its
required database and security configuration:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Once the backend is running, execute this command from another terminal in `admin-backend/`:

```sh
mvn springdoc-openapi:generate
```

The Maven plugin fetches `http://localhost:8086/v3/api-docs.yaml`. The `local` profile enables
this endpoint; it is disabled by default.

## Security

- Enforce method-level role-based access with `@PreAuthorize`.
- Chatbot configuration reads require `reader` or `writer`; writes require `writer`. Request
  authorization happens before path and body validation. Service consumers need a bearer-token
  identity with one of these roles. The optional permission-based profile does not automatically
  supply these roles and must be verified before use.
- The resource-server filter accepts valid bearer-authenticated configuration writes without a
  CSRF token; this behavior is tested with the actual filter chain. CSRF is not globally disabled
  by this feature. Do not assume `refarch.security.csrf-whitelisted` is wired into this service.

## Chatbot Configuration API

`GET /chatbots/{chatbotId}/configuration` returns the explicitly active configuration, its model
and all tool assignments, including inactive assignments. The `/chatbots/{chatbotId}/configurations`
collection provides list, create, detail, full replacement, activation and inactive deletion;
configuration-specific `/tools` routes manage assignments to existing catalogue tools. Consult
the generated OpenAPI and `specs/20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md`
for request shapes, roles and error codes.

The V004 migration preserves existing configurations and marks them inactive; an administrator
must explicitly select one. Only one configuration per chatbot can be active. Runtime credentials,
client generation and adapter integration are follow-up coordination with `muchabo-backend/`;
this feature does not change the runtime or clients.

## Verification and Migrations

- Run `mvn clean verify`, including Spotless, PMD, SpotBugs, and Find Security Bugs.
- Use versioned Flyway SQL migrations for admin schema changes. Run `mvn flyway:migrate` with
  the appropriate database configuration and `-Dflyway.locations=classpath:db/migration/schema`
  for explicit migration execution.

## Container Deployment

The Dockerfile packages a previously built JAR from `target/` in a Red Hat UBI OpenJDK 25
runtime image. From this directory, build the JAR and image with:

```sh
mvn clean verify
docker build -t muchabo-admin-backend .
```

Configure the database, identity provider, and other Spring settings for the target environment.
