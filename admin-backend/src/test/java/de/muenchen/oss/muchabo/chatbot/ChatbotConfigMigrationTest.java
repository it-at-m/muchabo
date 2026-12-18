package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.muenchen.oss.muchabo.TestUtils;
import de.muenchen.oss.muchabo.mcp.ChatbotTool;
import de.muenchen.oss.muchabo.mcp.McpServer;
import de.muenchen.oss.muchabo.mcp.McpTool;
import de.muenchen.oss.muchabo.model.Model;
import de.muenchen.oss.muchabo.theentity.TheEntity;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class ChatbotConfigMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Test
    void givenExistingConfigurations_thenUpgradeAndEnforceOneActivePerChatbot() throws SQLException {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration/schema").target("003").load().migrate();

        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO model (id, model_name) VALUES ('00000000-0000-0000-0000-000000000001', 'model')");
            statement.executeUpdate(
                    "INSERT INTO chatbot (id, name) VALUES ('00000000-0000-0000-0000-000000000001', 'one'), ('00000000-0000-0000-0000-000000000002', 'two')");
            statement.executeUpdate("""
                    INSERT INTO chatbot_config (id, chatbot_id, model_id, prompt, temperature, version)
                    VALUES ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', '', 0, ''),
                           ('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', '', 0, ''),
                           ('00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', '', 0, '')
                    """);

            Flyway flyway = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration/schema").load();
            flyway.migrate();
            flyway.validate();
            validateEntitySchema();

            try (var rows = statement.executeQuery("SELECT count(*) FROM chatbot_config WHERE NOT is_active")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getInt(1)).isEqualTo(3);
            }
            statement.executeUpdate(
                    "UPDATE chatbot_config SET is_active = true WHERE id IN ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000003')");
            assertThatThrownBy(() -> statement.executeUpdate(
                    "UPDATE chatbot_config SET is_active = true WHERE id = '00000000-0000-0000-0000-000000000002'"))
                    .isInstanceOf(SQLException.class);
            try (var rows = statement.executeQuery("SELECT count(*) FROM chatbot_config WHERE is_active")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getInt(1)).isEqualTo(2);
            }
            statement.executeUpdate("ALTER TABLE chatbot_config DROP COLUMN is_active");
            assertThatThrownBy(this::validateEntitySchema).hasMessageContaining("is_active");
        }
    }

    private void validateEntitySchema() {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.connection.url", POSTGRES.getJdbcUrl())
                .applySetting("hibernate.connection.username", POSTGRES.getUsername())
                .applySetting("hibernate.connection.password", POSTGRES.getPassword())
                .applySetting("hibernate.hbm2ddl.auto", "validate")
                .applySetting("hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl")
                .build();
        try {
            try (var factory = new MetadataSources(registry)
                    .addAnnotatedClass(TheEntity.class).addAnnotatedClass(Chatbot.class).addAnnotatedClass(ChatbotConfig.class)
                    .addAnnotatedClass(Model.class).addAnnotatedClass(McpServer.class).addAnnotatedClass(McpTool.class)
                    .addAnnotatedClass(ChatbotTool.class).buildMetadata().buildSessionFactory()) {
                assertThat(factory.isOpen()).isTrue();
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
