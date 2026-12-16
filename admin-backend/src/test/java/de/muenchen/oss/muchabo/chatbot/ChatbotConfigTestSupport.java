package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
                "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema"
        }
)
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class ChatbotConfigTestSupport {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RestTestClient client;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE chatbot_tool, chatbot_config, mcp_tool, mcp_server, chatbot, model CASCADE");
    }

    protected UUID chatbot() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO chatbot(id, name) VALUES (?, ?)", id, "bot");
        return id;
    }

    protected UUID model() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO model(id, model_name) VALUES (?, ?)", id, "model-" + id);
        return id;
    }

    protected UUID config(UUID chatbotId, UUID modelId, boolean active, String prompt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO chatbot_config(id, chatbot_id, model_id, prompt, temperature, version, is_active) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, chatbotId, modelId, prompt, 0.25, "v1", active);
        return id;
    }

    protected UUID server() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO mcp_server(id, name, url) VALUES (?, ?, ?)", id, "server", "https://example.org");
        return id;
    }

    protected UUID tool(UUID serverId, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO mcp_tool(id, mcp_server_id, name) VALUES (?, ?, ?)", id, serverId, name);
        return id;
    }

    protected UUID assignment(UUID configId, UUID toolId, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO chatbot_tool(id, chatbot_config_id, mcp_tool_id, is_active) VALUES (?, ?, ?, ?)",
                id, configId, toolId, active);
        return id;
    }
}
