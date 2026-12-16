package de.muenchen.oss.muchabo.chatbot;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class ActiveConfigurationContractTest extends ChatbotConfigTestSupport {

    @Test
    void givenReaderAndWriter_thenReturnActiveConfigurationWithBothToolStates() {
        UUID bot = chatbot();
        UUID model = model();
        UUID active = config(bot, model, true, "secret prompt");
        config(bot, model, false, "previous");
        UUID server = server();
        UUID firstTool = tool(server, "active tool");
        UUID secondTool = tool(server, "inactive tool");
        UUID first = assignment(active, firstTool, true);
        UUID second = assignment(active, secondTool, false);

        for (String role : new String[] { "reader", "writer" }) {
            client.get().uri("/chatbots/{id}/configuration", bot)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + role).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(active.toString())
                    .jsonPath("$.chatbotId").isEqualTo(bot.toString())
                    .jsonPath("$.model.id").isEqualTo(model.toString())
                    .jsonPath("$.model.modelName").isEqualTo("model-" + model)
                    .jsonPath("$.prompt").isEqualTo("secret prompt")
                    .jsonPath("$.temperature").isEqualTo(0.25)
                    .jsonPath("$.version").isEqualTo("v1")
                    .jsonPath("$.createdAt").exists()
                    .jsonPath("$.active").isEqualTo(true)
                    .jsonPath("$.tools.length()").isEqualTo(2)
                    .jsonPath("$.tools[?(@.id == '" + first + "' && @.toolId == '" + firstTool + "' && @.serverId == '" + server + "' && @.active == true)]")
                    .exists()
                    .jsonPath("$.tools[?(@.id == '" + second + "' && @.toolId == '" + secondTool + "' && @.serverId == '" + server + "' && @.active == false)]")
                    .exists();
        }
    }

    @Test
    void givenMissingChatbotOrSelection_thenReturnDistinctErrors() {
        UUID bot = chatbot();
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("ACTIVE_CONFIGURATION_NOT_FOUND");
        client.get().uri("/chatbots/{id}/configuration", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
    }

    @Test
    void givenUnauthorizedRequests_thenDenyWithoutExposingContents() {
        UUID bot = chatbot();
        config(bot, model(), true, "secret prompt");
        client.get().uri("/chatbots/{id}/configuration", bot).exchange().expectStatus().isUnauthorized();
        client.get().uri("/chatbots/{id}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer unprivileged")
                .exchange().expectStatus().isForbidden().expectBody(String.class)
                .value(body -> org.assertj.core.api.Assertions.assertThat(body == null ? "" : body).doesNotContain("secret prompt"));
    }
}
