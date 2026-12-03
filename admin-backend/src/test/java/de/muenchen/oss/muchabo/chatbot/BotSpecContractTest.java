package de.muenchen.oss.muchabo.chatbot;

import static de.muenchen.oss.muchabo.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import de.muenchen.oss.muchabo.TestSecurityConfiguration;
import de.muenchen.oss.muchabo.TestUtils;
import jakarta.validation.Validator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.locations=classpath:db/migration/schema",
                "springdoc.api-docs.enabled=true" })
@AutoConfigureRestTestClient
@ActiveProfiles(SPRING_TEST_PROFILE)
@Import(TestSecurityConfiguration.class)
class BotSpecContractTest {

    private static final Path FIXTURE_PATH = Path.of("..", "specs", "002-create-configured-chatbot", "contracts", "fixtures", "bot-spec-cases.json");

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse(TestUtils.getImageFromDockerCompose("postgres")));

    @Autowired
    private JsonMapper mapper;
    @Autowired
    private Validator validator;
    @Autowired
    private RestTestClient client;

    @TestFactory
    Stream<DynamicTest> givenSharedFixtures_thenRequestConstraintsMatch() throws Exception {
        final JsonNode root = mapper.readTree(Files.readString(FIXTURE_PATH));
        final List<DynamicTest> tests = new ArrayList<>();
        for (final JsonNode testCase : root.path("cases")) {
            final String id = testCase.path("id").asString();
            if ("invalid-missing-model".equals(id) || "not-applicable".equals(testCase.path("adminExpected").asString())) {
                // Reference existence and resolved-spec rules are tested at their respective boundaries.
                continue;
            }
            final boolean expected = "accept".equals(testCase.path("adminExpected").asString());
            tests.add(dynamicTest(id, () -> {
                final Class<?> requestType = Class.forName("de.muenchen.oss.muchabo.chatbot.dto.ChatbotCreateRequestDTO");
                try {
                    final Object request = mapper.treeToValue(testCase.path("request"), requestType);
                    assertThat(validator.validate(request).isEmpty()).as(id).isEqualTo(expected);
                } catch (final JacksonException exception) {
                    assertThat(expected).as(id + " must deserialize if valid").isFalse();
                }
            }));
        }
        return tests.stream();
    }

    @Test
    void givenOpenApi_thenChatbotOperationsAndSpecificationAreDocumented() {
        client.get().uri("/v3/api-docs").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.paths['/chatbots'].post").exists()
                .jsonPath("$.paths['/chatbots'].post.responses['409']").doesNotExist()
                .jsonPath("$.paths['/chatbots/{chatbotId}'].get").exists()
                .jsonPath("$.paths['/chatbots/{chatbotId}'].get.responses['400']").exists()
                .jsonPath("$.components.schemas.BotSpecificationDTO").exists();
    }

    @Test
    void givenOpenApi_thenOptionalDefaultsAndErrorsMatchTheContract() {
        final byte[] document = client.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        assertThat(document).isNotNull();
        final JsonNode root = mapper.readTree(document);
        final JsonNode schemas = root.path("components").path("schemas");
        assertThat(schemas.path("ChatbotConfigurationDTO").path("required").values())
                .noneMatch(value -> "tools".equals(value.asString()));
        assertThat(schemas.path("ChatbotToolRequestDTO").path("required").values())
                .noneMatch(value -> "active".equals(value.asString()));
        assertThat(schemas.path("ChatbotToolRequestDTO").path("properties").path("active").path("default").asBoolean()).isTrue();
        assertThat(root.path("paths").path("/chatbots").path("post").path("responses").path("400")
                .path("content").path("application/problem+json").path("schema").path("$ref").asString())
                .endsWith("/ProblemDetail");
    }

    @Test
    @EnabledIfSystemProperty(named = "export.openapi", matches = "true")
    void exportOpenApi() throws Exception {
        final byte[] document = client.get().uri("/v3/api-docs.yaml")
                .header("X-Forwarded-Host", "localhost:8086").header("X-Forwarded-Proto", "http")
                .exchange().expectStatus().isOk().expectBody().returnResult().getResponseBody();
        assertThat(document).isNotNull();
        Files.write(Path.of("api-spec", "admin-backend.yaml"), document);
    }
}
