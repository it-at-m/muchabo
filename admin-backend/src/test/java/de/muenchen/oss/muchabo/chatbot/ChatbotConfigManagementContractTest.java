package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ChatbotConfigManagementContractTest extends ChatbotConfigTestSupport {
    @Test
    void givenInvalidConfigurationFields_thenExplainTheConstraintWithoutEchoingValues() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        String[] bodies = {
                "{\"modelId\":null,\"prompt\":\"protected prompt\",\"temperature\":0.5,\"version\":\"v\"}",
                "{\"modelId\":\"" + model + "\",\"prompt\":null,\"temperature\":0.5,\"version\":\"v\"}",
                "{\"modelId\":\"" + model + "\",\"prompt\":\"protected prompt\",\"temperature\":\"bad\",\"version\":\"v\"}",
                "{\"modelId\":\"" + model + "\",\"prompt\":\"protected prompt\",\"temperature\":0.5,\"version\":\"123456789012345678901\"}"
        };
        String[] fields = { "modelId", "prompt", "temperature", "version" };
        for (int i = 0; i < bodies.length; i++) {
            String field = fields[i];
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(bodies[i]).exchange().expectStatus().isBadRequest().expectBody(String.class)
                    .value(body -> assertThat(body).contains("INVALID_INPUT", field).doesNotContain("protected prompt", "123456789012345678901"));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isZero();
    }

    private String payload(UUID model, String prompt, String version) {
        return "{\"modelId\":\"" + model + "\",\"prompt\":\"" + prompt + "\",\"temperature\":0.5,\"version\":\"" + version + "\"}";
    }

    @Test
    void givenConfigurations_thenCreateListInspectAndUpdateDistinctRecords() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        String request = payload(model, "initial", "same");
        String first = client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isCreated()
                .expectBody(String.class).returnResult().getResponseBody();
        String firstId = JsonPath.read(first, "$.id");
        String createdAt = JsonPath.read(first, "$.createdAt");
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request).exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.active").isEqualTo(false).jsonPath("$.tools.length()").isEqualTo(0);
        client.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo(firstId).jsonPath("$[0].version").isEqualTo("same");
        client.get().uri(path + "/" + firstId).header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.prompt").isEqualTo("initial");
        client.put().uri(path + "/" + firstId).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(payload(model, "updated", "same"))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(firstId)
                .jsonPath("$.createdAt").isEqualTo(createdAt).jsonPath("$.prompt").isEqualTo("updated");
    }

    @Test
    void givenEmptyListAndUnknownChatbot_thenReturnDifferentOutcomes() {
        UUID bot = chatbot();
        client.get().uri("/chatbots/{id}/configurations", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(0);
        client.get().uri("/chatbots/{id}/configurations", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
    }

    @Test
    void givenInvalidBodiesAndReferences_thenRejectWithoutChanges() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        for (String body : new String[] { "{", "{}", "{\"modelId\":null}",
                payload(model, "prompt", "v").replace("}", ",\"active\":true}"),
                payload(model, "prompt", "v").replace("0.5", "1e400"),
                payload(model, "prompt", "v").replace("0.5", "\"0.5\""),
                payload(model, "prompt", "v").replace("\"prompt\"", "null"),
                payload(UUID.randomUUID(), "prompt", "v"),
                payload(model, "prompt", "123456789012345678901") }) {
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        client.post().uri("/chatbots/not-a-uuid/configurations").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(payload(model, "p", "v"))
                .exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isZero();
    }

    @Test
    void givenExtremeNumericExponent_thenRejectCreateAndUpdateWithoutChanges() {
        UUID bot = chatbot();
        UUID model = model();
        UUID existing = config(bot, model, false, "existing");
        String path = "/chatbots/" + bot + "/configurations";
        for (String number : new String[] { "1e-2147483648", "1e-400", "1e400" }) {
            String body = payload(model, "changed", "v").replace("0.5", number);
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange()
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
            client.put().uri(path + "/" + existing).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange()
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, existing)).isEqualTo("existing");
    }

    @Test
    void givenInvalidTextCharacters_thenRejectBeforePersistenceAndAcceptValidSurrogatePairs() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        String nul = "\\u0000";
        String unpairedSurrogate = "\\ud800";
        for (String body : new String[] {
                payload(model, nul, "v"), payload(model, "prompt", nul),
                payload(model, unpairedSurrogate, "v"), payload(model, "prompt", unpairedSurrogate)
        }) {
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange()
                    .expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isZero();

        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(payload(model, "emoji 😀", "v😀"))
                .exchange().expectStatus().isCreated().expectBody()
                .jsonPath("$.prompt").isEqualTo("emoji 😀").jsonPath("$.version").isEqualTo("v😀");
    }

    @Test
    void givenMalformedBodyAndMissingResources_thenResolveResourcesFirst() {
        UUID bot = chatbot();
        String missingBotPath = "/chatbots/" + UUID.randomUUID() + "/configurations";
        client.post().uri(missingBotPath).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
        client.put().uri(missingBotPath + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
        client.put().uri("/chatbots/{bot}/configurations/{id}", bot, UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON).body("{")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");

        UUID existing = config(bot, model(), false, "existing");
        client.put().uri("/chatbots/{bot}/configurations/{id}", bot, existing)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON).body("{")
                .exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
    }

    @Test
    void givenReaderAndMalformedInput_thenDenyWrite() {
        UUID bot = chatbot();
        client.post().uri("/chatbots/{id}/configurations", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange().expectStatus().isForbidden();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isZero();
    }

    @Test
    void givenScopedDetailAndTimestampTies_thenUseParentAndUuidOrder() {
        UUID bot = chatbot();
        UUID other = chatbot();
        UUID model = model();
        UUID first = config(bot, model, false, "first");
        UUID second = config(bot, model, false, "second");
        jdbc.update("UPDATE chatbot_config SET created_at = '2026-01-01T00:00:00Z' WHERE chatbot_id = ?", bot);
        String earlier = first.toString().compareTo(second.toString()) < 0 ? first.toString() : second.toString();
        client.get().uri("/chatbots/{bot}/configurations", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$[0].id").isEqualTo(earlier);
        client.get().uri("/chatbots/{bot}/configurations/{id}", other, first).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");
    }
}
