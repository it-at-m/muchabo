package de.muenchen.oss.muchabo.chatbot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class ActiveConfigurationIntegrationTest extends ChatbotConfigTestSupport {

    @MockitoSpyBean
    private ChatbotConfigRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Test
    void givenSelectedConfiguration_thenReturnItWithEmptyTools() {
        UUID bot = chatbot();
        UUID model = model();
        config(bot, model, false, "old");
        UUID active = config(bot, model, true, "selected");
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.id").isEqualTo(active.toString()).jsonPath("$.prompt").isEqualTo("selected")
                .jsonPath("$.tools.length()").isEqualTo(0);
    }

    @Test
    void givenMultipleInactiveConfigurations_thenReturnMissingSelection() {
        UUID bot = chatbot();
        UUID model = model();
        config(bot, model, false, "first");
        config(bot, model, false, "second");
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("ACTIVE_CONFIGURATION_NOT_FOUND");
    }

    @Test
    void givenNonFiniteStoredTemperature_thenFailSafely() {
        UUID bot = chatbot();
        UUID active = config(bot, model(), true, "secret prompt");
        jdbc.update("UPDATE chatbot_config SET temperature = 'Infinity'::float8 WHERE id = ?", active);
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().is5xxServerError().expectBody()
                .jsonPath("$.code").isEqualTo("CONFIGURATION_RETRIEVAL_FAILED")
                .jsonPath("$.prompt").doesNotExist();
    }

    @Test
    void givenStorageFailure_thenReturnSafeRetrievalError() {
        UUID bot = chatbot();
        config(bot, model(), true, "secret prompt");
        doThrow(new IllegalStateException("internal secret database details"))
                .when(repository).findByChatbotIdAndActiveTrue(bot);
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().is5xxServerError().expectBody(String.class)
                .value(body -> org.assertj.core.api.Assertions.assertThat(body)
                        .contains("CONFIGURATION_RETRIEVAL_FAILED").doesNotContain("secret", "database details"));
    }

    @Test
    void givenConcurrentRelatedChanges_thenReturnOneConsistentSnapshot() throws Exception {
        UUID bot = chatbot();
        UUID model = model();
        UUID active = config(bot, model, true, "before");
        UUID tool = tool(server(), "before-tool");
        assignment(active, tool, true);

        try (var executor = Executors.newSingleThreadExecutor()) {
            doAnswer(invocation -> {
                ChatbotConfig selected = entityManager.find(ChatbotConfig.class, active);
                executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    jdbc.update("UPDATE chatbot_config SET prompt = 'after' WHERE id = ?", active);
                    jdbc.update("UPDATE model SET model_name = 'after-model' WHERE id = ?", model);
                    jdbc.update("UPDATE mcp_tool SET name = 'after-tool' WHERE id = ?", tool);
                })).get(10, TimeUnit.SECONDS);
                return Optional.of(selected);
            }).when(repository).findByChatbotIdAndActiveTrue(any());

            client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                    .exchange().expectStatus().isOk().expectBody()
                    .jsonPath("$.prompt").isEqualTo("before")
                    .jsonPath("$.model.modelName").isEqualTo("model-" + model)
                    .jsonPath("$.tools[0].toolName").isEqualTo("before-tool");
        }
    }
}
