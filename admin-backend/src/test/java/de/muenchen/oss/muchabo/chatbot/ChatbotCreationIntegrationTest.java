package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import java.nio.charset.StandardCharsets;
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
class ChatbotCreationIntegrationTest {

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
    private UUID modelId;

    @BeforeEach
    void createModel() {
        modelId = UUID.randomUUID();
        jdbc.update("INSERT INTO model (id, model_name) VALUES (?, ?)", modelId, "model-" + modelId);
    }

    @Test
    void givenValidConfiguration_thenCreatedChatbotCanBeRetrieved() {
        final JsonNode created = create("Example");
        final String chatbotId = created.path("id").asString();
        final JsonNode config = created.path("configurations").get(0);

        assertThat(chatbotId).isNotBlank();
        assertThat(config.path("id").asString()).isNotBlank().isNotEqualTo(chatbotId);
        assertThat(config.path("modelId").asString()).isEqualTo(modelId.toString());
        assertThat(config.path("prompt").asString()).isEqualTo("Example prompt");
        assertThat(config.path("temperature").asDouble()).isEqualTo(0.7);
        assertThat(config.path("version").asString()).isEqualTo("v1");
        assertThat(config.path("createdAt").asString()).isNotBlank();
        assertThat(config.path("tools").size()).isZero();

        final byte[] response = client.get().uri("/chatbots/{id}", chatbotId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        assertThat(response).isNotNull();
        assertThat(mapper.readTree(response)).isEqualTo(created);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot WHERE id = ?", Integer.class, UUID.fromString(chatbotId)))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE chatbot_id = ?", Integer.class, UUID.fromString(chatbotId)))
                .isEqualTo(1);
    }

    @Test
    void givenDuplicateNamesAndVersions_thenRecordsRemainDistinct() {
        final JsonNode first = create("Same name");
        final JsonNode second = create("Same name");
        assertThat(first.path("id").asString()).isNotEqualTo(second.path("id").asString());

        final UUID chatbotId = UUID.fromString(first.path("id").asString());
        jdbc.update("INSERT INTO chatbot_config (id, chatbot_id, model_id, prompt, temperature, version) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), chatbotId, modelId, "Another prompt", 0.7, "v1");
        final byte[] response = client.get().uri("/chatbots/{id}", chatbotId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        assertThat(response).isNotNull();
        assertThat(mapper.readTree(response).path("configurations").size()).isEqualTo(2);
    }

    private JsonNode create(final String name) {
        final String request = """
                {"name":"%s","configuration":{"modelId":"%s","prompt":"Example prompt",
                "temperature":0.7,"version":"v1"}}
                """.formatted(name, modelId);
        final byte[] response = client.post().uri("/chatbots").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request.getBytes(StandardCharsets.UTF_8))
                .exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBody();
        assertThat(response).isNotNull();
        return mapper.readTree(response);
    }
}
