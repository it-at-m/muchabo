# Admin Backend

## Technology Stack

- Java 25 and Maven
- Spring Boot: Web MVC, Data JPA, Security, OAuth2 resource server, and Actuator
- PostgreSQL and Flyway for persistence and database migrations
- Spotless, PMD, SpotBugs, and Find Security Bugs for code quality
- Spring Boot Test, Testcontainers, ArchUnit, and JaCoCo for testing and coverage

## Local Development

The conventional local port is `8086`; deployed configuration is authoritative.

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
