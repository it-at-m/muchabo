package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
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

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
class ChatbotRollbackIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private RestTestClient client;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void givenConfigurationSaveFailure_thenNoPartialRecordsRemain() {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "rollback-" + modelId);
        jdbc.execute("CREATE FUNCTION test_reject_config() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test failure'; END $$");
        jdbc.execute("CREATE TRIGGER test_reject_config BEFORE INSERT ON chatbot_config FOR EACH ROW EXECUTE FUNCTION test_reject_config()");
        try {
            final String request = """
                    {"name":"Rollback test","configuration":{"modelId":"%s","prompt":"Example",
                    "temperature":0.7,"version":"v1"}}
                    """.formatted(modelId);
            final byte[] body = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().is5xxServerError()
                    .expectBody().returnResult().getResponseBody();
            assertThat(body).isNotNull();
            assertThat(new String(body, java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("test failure", "INSERT", "Rollback test");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, "Rollback test")).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool", Integer.class)).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER test_reject_config ON chatbot_config");
            jdbc.execute("DROP FUNCTION test_reject_config()");
        }
    }
}
