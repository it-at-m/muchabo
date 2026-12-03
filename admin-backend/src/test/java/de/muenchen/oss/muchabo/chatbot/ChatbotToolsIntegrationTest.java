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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
class ChatbotToolsIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper mapper;
    private UUID modelId;
    private UUID serverId;
    private UUID firstTool;
    private UUID secondTool;

    @BeforeEach
    void createReferences() {
        modelId = UUID.randomUUID();
        serverId = UUID.randomUUID();
        firstTool = UUID.randomUUID();
        secondTool = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "tools-" + modelId);
        jdbc.update("INSERT INTO mcp_server (id, name, url) VALUES (?, ?, ?)", serverId, "Example server", "https://example.invalid/mcp");
        jdbc.update("INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES (?, ?, ?)", firstTool, serverId, "search");
        jdbc.update("INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES (?, ?, ?)", secondTool, serverId, "lookup");
    }

    @Test
    void givenTwoTools_thenDefaultAndInactiveStatesArePreserved() {
        final String request = """
                {"name":"Tool bot","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1",
                "tools":[{"toolId":"%s"},{"toolId":"%s","active":false}]}}
                """.formatted(modelId, firstTool, secondTool);
        final byte[] response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isCreated()
                .expectBody().returnResult().getResponseBody();
        assertThat(response).isNotNull();
        final JsonNode created = mapper.readTree(response);
        final JsonNode tools = created.path("configurations").get(0).path("tools");
        assertThat(tools.size()).isEqualTo(2);
        assertThat(tools.valueStream().filter(tool -> firstTool.toString().equals(tool.path("toolId").asString()))
                .findFirst().orElseThrow().path("active").asBoolean()).isTrue();
        assertThat(tools.valueStream().filter(tool -> secondTool.toString().equals(tool.path("toolId").asString()))
                .findFirst().orElseThrow().path("active").asBoolean()).isFalse();

        final byte[] retrieved = client.get().uri("/chatbots/{id}", created.path("id").asString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        assertThat(retrieved).isNotNull();
        final JsonNode retrievedTools = mapper.readTree(retrieved).path("configurations").get(0).path("tools");
        assertThat(retrievedTools.size()).isEqualTo(2);
        assertThat(retrievedTools.valueStream().filter(tool -> secondTool.toString().equals(tool.path("toolId").asString()))
                .findFirst().orElseThrow().path("active").asBoolean()).isFalse();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE mcp_tool_id = ?", Boolean.class, firstTool)).isTrue();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE mcp_tool_id = ?", Boolean.class, secondTool)).isFalse();
        assertThat(jdbc.queryForObject("SELECT name FROM mcp_tool WHERE id = ?", String.class, firstTool)).isEqualTo("search");
        assertThat(jdbc.queryForObject("SELECT name FROM mcp_tool WHERE id = ?", String.class, secondTool)).isEqualTo("lookup");
        assertThat(jdbc.queryForObject("SELECT model_name FROM model WHERE id = ?", String.class, modelId)).isEqualTo("tools-" + modelId);
    }

    @Test
    void givenNullActiveState_thenRequestIsRejected() {
        final String request = """
                {"name":"Null state","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1",
                "tools":[{"toolId":"%s","active":null}]}}
                """.formatted(modelId, firstTool);
        client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isBadRequest();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, "Null state")).isZero();
    }
}
