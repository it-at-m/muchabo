package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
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
class ChatbotValidationIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;
    private UUID modelId;

    @BeforeEach
    void createModel() {
        modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "validation-" + modelId);
    }

    @Test
    void givenMissingPrompt_thenErrorIdentifiesField() {
        reject("{\"name\":\"Example\",\"configuration\":{\"modelId\":\"" + modelId
                + "\",\"temperature\":0.7,\"version\":\"v1\"}}", "configuration.prompt");
    }

    @Test
    void givenOversizedNameAndVersion_thenErrorsIdentifyFields() {
        reject(request("n".repeat(101), "0.7", "v1"), "name");
        reject(request("Example", "0.7", "v".repeat(21)), "configuration.version");
    }

    @Test
    void givenMaximumNameAndVersionLengths_thenCreationSucceeds() {
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request("n".repeat(100), "0.7", "v".repeat(20)))
                .exchange().expectStatus().isCreated();
    }

    @Test
    void givenStringTemperature_thenErrorIdentifiesField() {
        reject(request("Example", "\"0.7\"", "v1"), "configuration.temperature");
    }

    @Test
    void givenUnknownModel_thenErrorIdentifiesReference() {
        final String body = request("Example", "0.7", "v1").replace(modelId.toString(), UUID.randomUUID().toString());
        reject(body, "configuration.modelId");
    }

    @Test
    void givenEmptyAndWhitespaceValues_thenCreationSucceeds() {
        final String body = """
                {"name":"  ","configuration":{"modelId":"%s","prompt":"","temperature":-1,"version":""}}
                """.formatted(modelId);
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isCreated();
    }

    private String request(final String name, final String temperature, final String version) {
        return """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example","temperature":%s,"version":"%s"}}
                """.formatted(name, modelId, temperature, version);
    }

    private void reject(final String body, final String expectedField) {
        final String response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isBadRequest()
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(response).contains(expectedField);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
    }
}
