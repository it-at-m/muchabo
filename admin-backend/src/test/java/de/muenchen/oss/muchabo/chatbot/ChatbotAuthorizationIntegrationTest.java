package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import de.muenchen.oss.muchabo.TestUtils;
import de.muenchen.oss.muchabo.configuration.security.KeycloakPermissionsAuthoritiesConverter;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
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
@Import(ChatbotAuthorizationIntegrationTest.JwtConfiguration.class)
class ChatbotAuthorizationIntegrationTest {

    private static final UUID UNKNOWN_ID = UUID.fromString("00000000-0000-4000-8000-000000000099");
    private static final String VALID_BODY = """
            {"name":"Example","configuration":{"modelId":"00000000-0000-4000-8000-000000000099",
            "prompt":"Example","temperature":0.7,"version":"v1"}}
            """;
    private static final RSAKey KEY = newKey();

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;

    @Test
    void givenMissingOrInvalidJwt_thenRetrievalIsUnauthorized() throws JOSEException {
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).exchange().expectStatus().isUnauthorized();
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, "Bearer " + token("writer", newKey()))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void givenReaderOrNoRole_thenOnlyReaderMayRetrieve() throws JOSEException {
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, "Bearer " + token("reader", KEY))
                .exchange().expectStatus().isNotFound();
        client.get().uri("/chatbots/{id}", UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, "Bearer " + token("no-role", KEY))
                .exchange().expectStatus().isForbidden();
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer " + token("reader", KEY))
                .contentType(MediaType.APPLICATION_JSON).body(VALID_BODY).exchange().expectStatus().isForbidden();
    }

    @Test
    void givenWriter_thenCreationReachesReferenceValidation() throws JOSEException {
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer " + token("writer", KEY))
                .contentType(MediaType.APPLICATION_JSON).body(VALID_BODY).exchange().expectStatus().isBadRequest();
    }

    @Test
    void givenAnonymousInvalidCsrf_thenCreationIsDenied() {
        client.post().uri("/chatbots").header("X-CSRF-TOKEN", "invalid").contentType(MediaType.APPLICATION_JSON)
                .body(VALID_BODY).exchange().expectStatus().is4xxClientError();
    }

    static String token(final String role, final RSAKey signingKey) throws JOSEException {
        final List<String> roles = "no-role".equals(role) ? List.of() : List.of(role);
        final Instant now = Instant.now();
        final JWTClaimsSet claims = new JWTClaimsSet.Builder().subject(role).issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("resource_access", Map.of("test-client", Map.of("roles", roles))).build();
        final SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    static String validToken(final String role) throws JOSEException {
        return token(role, KEY);
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).generate();
        } catch (final JOSEException exception) {
            throw new IllegalStateException("Unable to create test signing key", exception);
        }
    }

    @TestConfiguration
    static class JwtConfiguration {
        @Bean
        JwtDecoder jwtDecoder() throws JOSEException {
            return NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
        }
    }
}

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles({ SPRING_TEST_PROFILE, "keycloak-permissions" })
@Import(ChatbotAuthorizationIntegrationTest.JwtConfiguration.class)
class ChatbotPermissionsAuthorizationIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @MockitoBean private KeycloakPermissionsAuthoritiesConverter converter;

    @BeforeEach
    void configurePermissions() {
        when(converter.convert(any(Jwt.class))).thenAnswer(invocation -> {
            final Jwt jwt = invocation.getArgument(0);
            return switch (jwt.getSubject()) {
            case "reader" -> List.of(new SimpleGrantedAuthority("MUCHABO_CHATBOT_READ"));
            case "writer" -> List.of(new SimpleGrantedAuthority("MUCHABO_CHATBOT_WRITE"));
            default -> List.of();
            };
        });
    }

    @Test
    void givenReaderPermission_thenOnlyRetrievalIsAllowed() throws JOSEException {
        final String token = ChatbotAuthorizationIntegrationTest.validToken("reader");
        client.get().uri("/chatbots/{id}", UUID.fromString("00000000-0000-4000-8000-000000000099"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange().expectStatus().isNotFound();
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).body("{}").exchange().expectStatus().isForbidden();
    }

    @Test
    void givenNoPermission_thenRetrievalIsForbidden() throws JOSEException {
        client.get().uri("/chatbots/{id}", UUID.fromString("00000000-0000-4000-8000-000000000099"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ChatbotAuthorizationIntegrationTest.validToken("no-role"))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void givenWritePermission_thenCreationReachesValidation() throws JOSEException {
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer " + ChatbotAuthorizationIntegrationTest.validToken("writer"))
                .contentType(MediaType.APPLICATION_JSON).body("{}").exchange().expectStatus().isBadRequest();
    }
}
