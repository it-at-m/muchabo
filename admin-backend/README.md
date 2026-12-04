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
- Configure Spring Boot RefArch CSRF exceptions with `refarch.security.csrf-whitelisted` and
  document why each exception is appropriate.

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
