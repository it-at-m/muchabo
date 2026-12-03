package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
@ExtendWith(OutputCaptureExtension.class)
class ChatbotToolValidationIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper mapper;
    private UUID modelId;
    private UUID serverId;
    private UUID toolId;

    @BeforeEach
    void createReferences() {
        modelId = UUID.randomUUID();
        serverId = UUID.randomUUID();
        toolId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "invalid-tools-" + modelId);
        jdbc.update("INSERT INTO mcp_server (id, name, url) VALUES (?, ?, ?)", serverId, "Example server", "https://example.invalid/mcp");
        jdbc.update("INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES (?, ?, ?)", toolId, serverId, "search");
    }

    @Test
    void givenDuplicateTool_thenRequestIsRejectedWithoutRecords() {
        reject("Duplicate tool", "[{\"toolId\":\"%s\"},{\"toolId\":\"%s\",\"active\":false}]".formatted(toolId, toolId));
    }

    @Test
    void givenMissingTool_thenRequestIsRejectedWithoutRecords() {
        reject("Missing tool", "[{\"toolId\":\"%s\"}]".formatted(UUID.randomUUID()));
    }

    @Test
    void givenDeletedServer_thenItsMissingToolIsRejected() {
        jdbc.update("DELETE FROM mcp_server WHERE id = ?", serverId);
        reject("Deleted server", "[{\"toolId\":\"%s\"}]".formatted(toolId));
    }

    @Test
    void givenCredentialBearingAddress_thenCreationDoesNotExposeIt(final CapturedOutput output) {
        final String marker = "private-server-credential";
        jdbc.update("UPDATE mcp_server SET url = ? WHERE id = ?", "https://user:" + marker + "@example.invalid/mcp", serverId);
        final String response = reject("Unsafe address", "[{\"toolId\":\"%s\"}]".formatted(toolId));
        assertThat(response).doesNotContain(marker);
        assertThat(output.getAll()).doesNotContain(marker);
    }

    @Test
    void givenChangedServerAddress_thenRetrievalDoesNotExposeCredentials(final CapturedOutput output) {
        final String request = request("Safe then changed", "[{\"toolId\":\"%s\"}]".formatted(toolId));
        final byte[] created = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isCreated()
                .expectBody().returnResult().getResponseBody();
        assertThat(created).isNotNull();
        final String chatbotId = mapper.readTree(created).path("id").asString();
        final String marker = "private-query-token";
        jdbc.update("UPDATE mcp_server SET url = ? WHERE id = ?", "https://example.invalid/mcp?token=" + marker, serverId);
        final String response = client.get().uri("/chatbots/{id}", chatbotId).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().is4xxClientError().expectBody(String.class).returnResult().getResponseBody();
        assertThat(response).doesNotContain(marker);
        assertThat(output.getAll()).doesNotContain(marker);
    }

    private String reject(final String name, final String tools) {
        final String response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request(name, tools)).exchange().expectStatus().isBadRequest()
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(response).contains("configuration.tools");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, name)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
        return response;
    }

    private String request(final String name, final String tools) {
        return """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1","tools":%s}}
                """.formatted(name, modelId, tools);
    }
}
