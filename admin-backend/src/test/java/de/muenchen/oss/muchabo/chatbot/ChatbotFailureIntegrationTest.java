package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import de.muenchen.oss.muchabo.chatbot.dto.BotSpecificationDTO;
import jakarta.validation.ValidationException;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
@ExtendWith(OutputCaptureExtension.class)
class ChatbotFailureIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void givenRejectedValue_thenResponseAndLogsDoNotEchoIt(final CapturedOutput output) {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "safe-" + modelId);
        final String marker = "private-rejected-marker";
        final String body = """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1"}}
                """.formatted(marker.repeat(6), modelId);
        final String response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isBadRequest()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(response).contains("name").doesNotContain(marker);
        assertThat(output.getAll()).doesNotContain(marker);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
    }

    @Test
    void givenCommitFailure_thenNoDataOrDiagnosticIsExposed(final CapturedOutput output) {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "commit-" + modelId);
        jdbc.execute("CREATE FUNCTION test_reject_commit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'private-commit-marker'; END $$");
        jdbc.execute("CREATE CONSTRAINT TRIGGER test_reject_commit AFTER INSERT ON chatbot_config DEFERRABLE INITIALLY DEFERRED "
                + "FOR EACH ROW EXECUTE FUNCTION test_reject_commit()");
        try {
            final String body = """
                    {"name":"Commit failure","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1"}}
                    """.formatted(modelId);
            final byte[] response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().is5xxServerError()
                    .expectBody().returnResult().getResponseBody();
            assertThat(response).isNotNull();
            assertThat(new String(response, StandardCharsets.UTF_8)).doesNotContain("private-commit-marker", "INSERT");
            assertThat(output.getAll()).doesNotContain("private-commit-marker");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, "Commit failure")).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER test_reject_commit ON chatbot_config");
            jdbc.execute("DROP FUNCTION test_reject_commit()");
        }
    }
}

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ChatbotPersistenceFailureIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private ChatbotConfigRepository configurations;

    @Test
    void givenDatabaseLockFailure_thenGenericErrorAndRollback(final CapturedOutput output) {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "failure-" + modelId);
        when(configurations.saveAndFlush(any(ChatbotConfig.class)))
                .thenThrow(new PessimisticLockingFailureException("private-database-marker"));
        final String name = "Database failure " + modelId;
        final String body = """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1"}}
                """.formatted(name, modelId);

        final String response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isEqualTo(500)
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(response).doesNotContain("private-database-marker");
        assertThat(output.getAll()).doesNotContain("private-database-marker");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, name)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
    }
}

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ChatbotValidatorFailureIntegrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired private RestTestClient client;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private Validator validator;

    @Test
    void givenValidatorFailure_thenCreationRollsBackSafely(final CapturedOutput output) {
        final UUID modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "validator-" + modelId);
        when(validator.validate(any(BotSpecificationDTO.class))).thenThrow(new ValidationException("private-validator-marker"));
        final String body = """
                {"name":"Validator failure","configuration":{"modelId":"%s","prompt":"Example","temperature":0.7,"version":"v1"}}
                """.formatted(modelId);
        final byte[] response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().is5xxServerError()
                .expectBody().returnResult().getResponseBody();

        assertThat(response).isNotNull();
        assertThat(new String(response, StandardCharsets.UTF_8)).doesNotContain("private-validator-marker");
        assertThat(output.getAll()).doesNotContain("private-validator-marker");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE name = ?", Integer.class, "Validator failure")).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE model_id = ?", Integer.class, modelId)).isZero();
    }
}
