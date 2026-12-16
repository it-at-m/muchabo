package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class ChatbotConfigActivationContractTest extends ChatbotConfigTestSupport {

    @Test
    void givenConfigurations_thenSwitchReselectAndDeleteOnlyInactive() {
        UUID bot = chatbot();
        UUID model = model();
        UUID first = config(bot, model, true, "first");
        UUID second = config(bot, model, false, "second");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(first, tool, true);
        String firstPath = "/chatbots/" + bot + "/configurations/" + first;
        String secondPath = "/chatbots/" + bot + "/configurations/" + second;
        client.delete().uri(firstPath).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange()
                .expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("ACTIVE_CONFIGURATION_DELETE_FORBIDDEN")
                .jsonPath("$.message").value(message -> assertThat(message.toString()).containsIgnoringCase("activate"));
        for (int i = 0; i < 2; i++) {
            client.put().uri(secondPath + "/activation").header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange()
                    .expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(second.toString()).jsonPath("$.active").isEqualTo(true);
        }
        client.get().uri(firstPath).header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.active").isEqualTo(false);
        client.delete().uri(firstPath).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNoContent();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool WHERE id = ?", Integer.class, assignment)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_tool WHERE id = ?", Integer.class, tool)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM model WHERE id = ?", Integer.class, model)).isEqualTo(1);
    }

    @Test
    void givenUnknownCrossChatbotAndUnauthorizedTargets_thenPreserveSelection() {
        UUID bot = chatbot();
        UUID other = chatbot();
        UUID model = model();
        UUID selected = config(bot, model, true, "selected");
        UUID foreign = config(other, model, false, "foreign");
        for (UUID target : new UUID[] { foreign, UUID.randomUUID() }) {
            client.put().uri("/chatbots/{bot}/configurations/{id}/activation", bot, target)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNotFound()
                    .expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");
        }
        client.put().uri("/chatbots/{bot}/configurations/{id}/activation", bot, selected)
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isForbidden();
        client.delete().uri("/chatbots/{bot}/configurations/{id}", bot, selected).exchange().expectStatus().isUnauthorized();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, selected)).isTrue();
    }
}
