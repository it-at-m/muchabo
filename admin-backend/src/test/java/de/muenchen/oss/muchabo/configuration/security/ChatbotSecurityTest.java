package de.muenchen.oss.muchabo.configuration.security;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
class ChatbotSecurityTest {

    private static final UUID UNKNOWN_ID = UUID.fromString("00000000-0000-4000-8000-000000000099");
    private static final String INVALID_MODEL_REQUEST = """
            {"name":"Example","configuration":{"modelId":"00000000-0000-4000-8000-000000000099",
            "prompt":"Example","temperature":0.7,"version":"v1"}}
            """;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private RestTestClient client;
    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void configureNoRole() {
        when(jwtDecoder.decode("no-role")).thenReturn(Jwt.withTokenValue("no-role").header("alg", "none")
                .claim("resource_access", Map.of("test-client", Map.of("roles", List.of()))).build());
    }

    @Test
    void givenAnonymous_thenRetrievalIsDenied() {
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void givenAnonymousPostWithInvalidCsrf_thenCreationIsDenied() {
        client.post().uri("/chatbots").header("X-CSRF-TOKEN", "invalid")
                .contentType(MediaType.APPLICATION_JSON).body(INVALID_MODEL_REQUEST).exchange().expectStatus().is4xxClientError();
    }

    @Test
    void givenAuthenticatedWithoutRole_thenRetrievalIsForbidden() {
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, "Bearer no-role")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void givenReader_thenRetrievalIsAllowedButCreationIsForbidden() {
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound();
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .contentType(MediaType.APPLICATION_JSON).body(INVALID_MODEL_REQUEST).exchange().expectStatus().isForbidden();
    }

    @Test
    void givenWriter_thenCreationReachesValidation() {
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(INVALID_MODEL_REQUEST).exchange().expectStatus().isBadRequest();
    }
}

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles({ SPRING_TEST_PROFILE, "keycloak-permissions" })
@Import(TestSecurityConfiguration.class)
class ChatbotPermissionsSecurityTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private RestTestClient client;
    @Autowired
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private KeycloakPermissionsAuthoritiesConverter converter;

    @BeforeEach
    void configurePermissions() {
        when(jwtDecoder.decode("no-role")).thenReturn(Jwt.withTokenValue("no-role").header("alg", "none").subject("no-role").build());
        when(converter.convert(any(Jwt.class))).thenAnswer(invocation -> {
            final Jwt jwt = invocation.getArgument(0);
            return switch (jwt.getTokenValue()) {
            case "reader" -> List.of(new SimpleGrantedAuthority("MUCHABO_CHATBOT_READ"));
            case "writer" -> List.of(new SimpleGrantedAuthority("MUCHABO_CHATBOT_WRITE"));
            default -> List.of();
            };
        });
    }

    @Test
    void givenNoPermission_thenRetrievalIsForbidden() {
        client.get().uri("/chatbots/{id}", UUID.fromString("00000000-0000-4000-8000-000000000099"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer no-role").exchange().expectStatus().isForbidden();
    }

    @Test
    void givenReadPermission_thenRetrievalIsAllowedButCreationIsForbidden() {
        client.get().uri("/chatbots/{id}", UUID.fromString("00000000-0000-4000-8000-000000000099"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isNotFound();
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .contentType(MediaType.APPLICATION_JSON).body("{}").exchange().expectStatus().isForbidden();
    }

    @Test
    void givenWritePermission_thenCreationReachesValidation() {
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{}").exchange().expectStatus().isBadRequest();
    }
}

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles({ SPRING_TEST_PROFILE, "no-security" })
@Import(TestSecurityConfiguration.class)
class ChatbotNoSecurityProfileTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private RestTestClient client;

    @Test
    void givenIsolatedDevelopmentProfile_thenLocalRetrievalDoesNotRequireJwt() {
        client.get().uri("/chatbots/{id}", UUID.fromString("00000000-0000-4000-8000-000000000099"))
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void givenIsolatedDevelopmentProfile_thenCsrfProtectionRemainsEnabled() {
        client.post().uri("/chatbots").contentType(MediaType.APPLICATION_JSON).body("{}")
                .exchange().expectStatus().isForbidden();
    }
}
