package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
class ChatbotUnicodeIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private RestTestClient client;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private JsonMapper mapper;

    @Test
    void givenLiteralAndEscapedUnicode_thenDecodedValuesArePreserved() {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "unicode-" + modelId);
        final String literal = "Cafe\u0301";
        final String escaped = "Cafe\\u0301";
        assertThat(create(modelId, literal)).isEqualTo(literal);
        assertThat(create(modelId, escaped)).isEqualTo(literal);
    }

    @Test
    void givenNameAndVersionBoundaries_thenOnlyValuesWithinLimitsAreAccepted() {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "boundary-" + modelId);
        expectStatus(modelId, "a".repeat(100), "v".repeat(20), 201);
        expectStatus(modelId, "a".repeat(101), "v1", 400);
        expectStatus(modelId, "Example", "v".repeat(21), 400);
    }

    private void expectStatus(final UUID modelId, final String name, final String version, final int status) {
        final String request = """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"%s"}}
                """.formatted(name, modelId, version);
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request.getBytes(StandardCharsets.UTF_8))
                .exchange().expectStatus().isEqualTo(status);
    }

    private String create(final UUID modelId, final String prompt) {
        final String request = """
                {"name":"Example","configuration":{"modelId":"%s","prompt":"%s","temperature":0.7,"version":"v1"}}
                """.formatted(modelId, prompt);
        final byte[] response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request.getBytes(StandardCharsets.UTF_8)).exchange().expectStatus().isCreated()
                .expectBody().returnResult().getResponseBody();
        assertThat(response).isNotNull();
        return mapper.readTree(response).path("configurations").get(0).path("prompt").asString();
    }
}
