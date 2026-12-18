package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ChatbotToolAssignmentContractTest extends ChatbotConfigTestSupport {
    @Test
    void givenInvalidAssignmentFields_thenExplainTheRequiredField() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(config, tool, true);
        String path = path(bot, config);
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"toolId\":null}").exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.message").value(message -> assertThat(message.toString()).contains("toolId"));
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":null}").exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.message").value(message -> assertThat(message.toString()).contains("active"));
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }

    private String path(UUID bot, UUID config) {
        return "/chatbots/" + bot + "/configurations/" + config + "/tools";
    }

    private String request(UUID tool) {
        return "{\"toolId\":\"" + tool + "\"}";
    }

    @Test
    void givenAssignment_thenCreateUpdateRejectDuplicatesAndRemove() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), true, "prompt");
        UUID server = server();
        UUID tool = tool(server, "lookup");
        String path = path(bot, config);
        String result = client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body(request(tool)).exchange().expectStatus().isCreated()
                .expectBody(String.class).returnResult().getResponseBody();
        String assignment = JsonPath.read(result, "$.id");
        assertThat((String) JsonPath.read(result, "$.toolId")).isEqualTo(tool.toString());
        assertThat((String) JsonPath.read(result, "$.toolName")).isEqualTo("lookup");
        assertThat((String) JsonPath.read(result, "$.serverId")).isEqualTo(server.toString());
        assertThat((Boolean) JsonPath.read(result, "$.active")).isTrue();
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(request(tool)).exchange().expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("TOOL_ALREADY_ASSIGNED");
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":false}").exchange().expectStatus().isOk().expectBody().jsonPath("$.active").isEqualTo(false);
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(request(tool)).exchange().expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("TOOL_ALREADY_ASSIGNED");
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.tools[0].active").isEqualTo(false);
        client.delete().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNoContent();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_tool WHERE id = ?", Integer.class, tool)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_server WHERE id = ?", Integer.class, server)).isEqualTo(1);
    }

    @Test
    void givenMissingReferencesAndMisownedAssignments_thenRejectChanges() {
        UUID bot = chatbot();
        UUID other = chatbot();
        UUID model = model();
        UUID config = config(bot, model, false, "one");
        UUID otherConfig = config(other, model, false, "two");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(otherConfig, tool, true);
        String path = path(bot, config);
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(request(UUID.randomUUID())).exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("TOOL_NOT_FOUND");
        client.post().uri(path(bot, otherConfig)).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(request(tool)).exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":false}").exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("ASSIGNMENT_NOT_FOUND");
        client.delete().uri(path + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("ASSIGNMENT_NOT_FOUND");
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }

    @Test
    void givenInvalidAndUnauthorizedWrites_thenRejectBeforeChangingData() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(config, tool, true);
        String path = path(bot, config);
        for (String body : new String[] { "{}", "{\"toolId\":null}", "{\"toolId\":\"bad\"}", request(tool).replace("}", ",\"active\":false}"), "{" }) {
            client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        for (String body : new String[] { "{}", "{\"active\":null}", "{\"active\":\"false\"}", "{\"active\":false,\"extra\":1}" }) {
            client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                    .body(body).exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body("{").exchange().expectStatus().isUnauthorized();
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer reader").contentType(MediaType.APPLICATION_JSON)
                .body("{").exchange().expectStatus().isForbidden();
        client.delete().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isForbidden();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }

    @Test
    void givenExtremeNumericExponent_thenRejectAssignmentCreateAndUpdateWithoutChanges() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(config, tool, true);
        String path = path(bot, config);
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"toolId\":1e-2147483648}").exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":1e-2147483648}").exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }

    @Test
    void givenMalformedBodyAndMissingResources_thenResolveResourcesFirst() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(config, tool, true);
        String missingBotPath = path(UUID.randomUUID(), UUID.randomUUID());
        client.post().uri(missingBotPath).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
        client.put().uri(missingBotPath + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CHATBOT_NOT_FOUND");
        client.post().uri(path(bot, UUID.randomUUID())).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");
        client.put().uri(path(bot, UUID.randomUUID()) + "/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON).body("{")
                .exchange().expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("CONFIGURATION_NOT_FOUND");
        client.put().uri(path(bot, config) + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("ASSIGNMENT_NOT_FOUND");

        client.put().uri(path(bot, config) + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.APPLICATION_JSON).body("{").exchange()
                .expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
    }

    @Test
    void givenUnsupportedMediaType_thenReturnUnsupportedMediaTypeResponse() {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        UUID assignment = assignment(config, tool, true);
        String path = path(bot, config);

        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.TEXT_PLAIN)
                .body("{\"toolId\":\"" + tool + "\"}").exchange()
                .expectStatus().isEqualTo(415).expectBody().jsonPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        client.put().uri(path + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .contentType(MediaType.TEXT_PLAIN).body("{\"active\":false}").exchange()
                .expectStatus().isEqualTo(415).expectBody().jsonPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }
}
