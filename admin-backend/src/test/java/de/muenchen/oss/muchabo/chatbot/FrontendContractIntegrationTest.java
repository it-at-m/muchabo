package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/// Runs the generated frontend client against a real isolated provider, not a response mock.
@EnabledIfSystemProperty(named = "frontend.contract", matches = "true")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "server.address=127.0.0.1", "spring.jpa.hibernate.ddl-auto=validate",
                "spring.flyway.locations=classpath:db/migration/schema" })
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FrontendContractIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private JdbcTemplate jdbc;
    @LocalServerPort private int port;

    @Test
    void generatedClientUsesRealProvider() throws Exception {
        final UUID model = UUID.randomUUID();
        final UUID server = UUID.randomUUID();
        final UUID firstTool = UUID.randomUUID();
        final UUID secondTool = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", model, "contract-" + model);
        jdbc.update("INSERT INTO mcp_server (id, name, url) VALUES (?, ?, ?)", server, "Contract server", "https://example.invalid/mcp");
        jdbc.update("INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES (?, ?, ?)", firstTool, server, "search");
        jdbc.update("INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES (?, ?, ?)", secondTool, server, "lookup");

        final String npm = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win") ? "npm.cmd" : "npm";
        final ProcessBuilder builder = new ProcessBuilder(npm, "exec", "--", "vitest", "run", "--config", "vitest.contract.config.ts")
                .directory(Path.of("..", "admin-frontend").toFile()).inheritIO();
        builder.environment().put("CONTRACT_BASE_URL", "http://127.0.0.1:" + port);
        builder.environment().put("CONTRACT_MODEL_ID", model.toString());
        builder.environment().put("CONTRACT_SERVER_ID", server.toString());
        builder.environment().put("CONTRACT_TOOL_1_ID", firstTool.toString());
        builder.environment().put("CONTRACT_TOOL_2_ID", secondTool.toString());
        builder.environment().put("CONTRACT_READER", "reader");
        builder.environment().put("CONTRACT_WRITER", "writer");
        builder.environment().put("CONTRACT_NO_ROLE", "no-role");
        builder.environment().put("CONTRACT_INVALID_TOKEN", "invalid-token");
        final Process process = builder.start();
        try {
            assertThat(process.waitFor(120, TimeUnit.SECONDS)).as("frontend contract test timeout").isTrue();
            assertThat(process.exitValue()).as("frontend contract test exit status").isZero();
        } finally {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(10, TimeUnit.SECONDS);
            }
        }
    }
}
