package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ChatbotConfigManagementIntegrationTest extends ChatbotConfigTestSupport {
    @Test
    void givenDecomposedUnicode_thenPreserveLiteralAndEscapedConfigurationText() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        String decomposed = "e\u0301";
        String[] representations = { decomposed, "\\u0065\\u0301" };
        for (String representation : representations) {
            String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"" + representation
                    + "\",\"temperature\":0.5,\"version\":\"" + representation + "\"}";
            String created = client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body.getBytes(StandardCharsets.UTF_8)).exchange().expectStatus().isCreated()
                    .expectBody(String.class).returnResult().getResponseBody();
            String id = com.jayway.jsonpath.JsonPath.read(created, "$.id");
            client.put().uri(path + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body.getBytes(StandardCharsets.UTF_8)).exchange().expectStatus().isOk();
            client.get().uri(path + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                    .exchange().expectStatus().isOk().expectBody().jsonPath("$.prompt").isEqualTo(decomposed)
                    .jsonPath("$.version").isEqualTo(decomposed);
            assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, UUID.fromString(id)))
                    .isEqualTo(decomposed);
        }
    }

    @Test
    void givenUnrelatedJsonRoute_thenKeepExistingUnicodeNormalization() {
        String decomposed = "xe\u0301";
        client.post().uri("/theEntity").header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(("{\"textAttribute\":\"" + decomposed + "\"}").getBytes(StandardCharsets.UTF_8)).exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.textAttribute").isEqualTo("x\u00e9");
    }

    @Test
    void givenUnderflowTemperatures_thenRejectNonzeroValuesWithoutChangingData() {
        UUID bot = chatbot();
        UUID model = model();
        UUID existing = config(bot, model, false, "original");
        String path = "/chatbots/" + bot + "/configurations";
        for (String value : new String[] { "1e-4000", "-1e-4000" }) {
            String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"changed\",\"temperature\":" + value + ",\"version\":\"v2\"}";
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
            client.put().uri(path + "/" + existing).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE chatbot_id = ?", Integer.class, bot)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, existing)).isEqualTo("original");
        for (String value : new String[] { "1e-323", "-1e-323", "0e-4000" }) {
            String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"ok\",\"temperature\":" + value + ",\"version\":\"v2\"}";
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isCreated();
        }
    }

    @Test
    void givenActiveAndInactiveConfigurations_thenPersistAllReplacementFields() {
        UUID bot = chatbot();
        UUID originalModel = model();
        UUID replacementModel = model();
        UUID active = config(bot, originalModel, true, "original active");
        UUID inactive = config(bot, originalModel, false, "original inactive");
        String body = "{\"modelId\":\"" + replacementModel
                + "\",\"prompt\":\"replacement prompt\",\"temperature\":-9.75,\"version\":\"v2\"}";

        for (UUID id : new UUID[] { active, inactive }) {
            Object created = jdbc.queryForObject("SELECT created_at FROM chatbot_config WHERE id = ?", Object.class, id);
            String createdAt = client.get().uri("/chatbots/{bot}/configurations/{id}", bot, id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk()
                    .expectBody(String.class).returnResult().getResponseBody();
            String createdAtValue = com.jayway.jsonpath.JsonPath.read(createdAt, "$.createdAt");
            client.put().uri("/chatbots/{bot}/configurations/{id}", bot, id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isOk();
            client.get().uri("/chatbots/{bot}/configurations/{id}", bot, id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk().expectBody()
                    .jsonPath("$.id").isEqualTo(id.toString())
                    .jsonPath("$.chatbotId").isEqualTo(bot.toString())
                    .jsonPath("$.model.id").isEqualTo(replacementModel.toString())
                    .jsonPath("$.model.modelName").isEqualTo("model-" + replacementModel)
                    .jsonPath("$.prompt").isEqualTo("replacement prompt")
                    .jsonPath("$.temperature").isEqualTo(-9.75)
                    .jsonPath("$.version").isEqualTo("v2")
                    .jsonPath("$.active").isEqualTo(id.equals(active))
                    .jsonPath("$.createdAt").isEqualTo(createdAtValue);
            assertThat(jdbc.queryForObject("SELECT created_at FROM chatbot_config WHERE id = ?", Object.class, id)).isEqualTo(created);
        }
    }

    @Test
    void givenEmptyWhitespaceAndFiniteTemperature_thenAcceptValues() {
        UUID bot = chatbot();
        UUID model = model();
        String path = "/chatbots/" + bot + "/configurations";
        String body = "{\"modelId\":\"" + model + "\",\"prompt\":\" \" ,\"temperature\":-123.5,\"version\":\"12345678901234567890\"}";
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(body).exchange().expectStatus().isCreated().expectBody()
                .jsonPath("$.prompt").isEqualTo(" ").jsonPath("$.version").isEqualTo("12345678901234567890")
                .jsonPath("$.temperature").isEqualTo(-123.5).jsonPath("$.active").isEqualTo(false);
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"modelId\":\"" + model + "\",\"prompt\":\"\",\"temperature\":3.0,\"version\":\"\"}")
                .exchange().expectStatus().isCreated();
    }

    @Test
    void givenActiveAndInactiveEdits_thenPreserveIdentityAndSelection() {
        UUID bot = chatbot();
        UUID model = model();
        UUID selected = config(bot, model, true, "before");
        UUID inactive = config(bot, model, false, "before");
        String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"after\",\"temperature\":12.5,\"version\":\"v1\"}";
        for (UUID id : new UUID[] { selected, inactive }) {
            Object created = jdbc.queryForObject("SELECT created_at FROM chatbot_config WHERE id = ?", Object.class, id);
            client.put().uri("/chatbots/{bot}/configurations/{id}", bot, id).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$.id").isEqualTo(id.toString()).jsonPath("$.active").isEqualTo(id.equals(selected));
            assertThat(jdbc.queryForObject("SELECT created_at FROM chatbot_config WHERE id = ?", Object.class, id)).isEqualTo(created);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE is_active", Integer.class)).isEqualTo(1);
    }

    @Test
    void givenInvalidUpdatesAndMissingParents_thenLeaveDataUnchanged() {
        UUID bot = chatbot();
        UUID model = model();
        UUID id = config(bot, model, true, "original");
        String bad = "{\"modelId\":\"" + UUID.randomUUID() + "\",\"prompt\":\"changed\",\"temperature\":1,\"version\":\"v1\"}";
        client.put().uri("/chatbots/{bot}/configurations/{id}", bot, id).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(bad).exchange().expectStatus().isBadRequest();
        client.put().uri("/chatbots/{bot}/configurations/{id}", UUID.randomUUID(), id).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(bad).exchange().expectStatus().isNotFound();
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, id)).isEqualTo("original");
    }

    @Test
    void givenDatabaseFailure_thenRollBackUpdate() {
        UUID bot = chatbot();
        UUID model = model();
        UUID id = config(bot, model, true, "original");
        jdbc.execute("CREATE FUNCTION reject_config_update() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected failure'; END $$");
        jdbc.execute("CREATE TRIGGER reject_config_update BEFORE UPDATE ON chatbot_config FOR EACH ROW EXECUTE FUNCTION reject_config_update()");
        try {
            String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"changed\",\"temperature\":1,\"version\":\"v1\"}";
            client.put().uri("/chatbots/{bot}/configurations/{id}", bot, id).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().is5xxServerError()
                    .expectBody().jsonPath("$.code").isEqualTo("INTERNAL_ERROR");
            assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, id)).isEqualTo("original");
            assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, id)).isTrue();
        } finally {
            jdbc.execute("DROP TRIGGER reject_config_update ON chatbot_config");
            jdbc.execute("DROP FUNCTION reject_config_update()");
        }
    }
}
