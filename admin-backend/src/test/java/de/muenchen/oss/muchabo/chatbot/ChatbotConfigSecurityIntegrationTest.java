package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

class ChatbotConfigSecurityIntegrationTest extends ChatbotConfigTestSupport {
    private record HeadRequest(String path, HttpStatus expectedStatus) {
    }

    @Test
    void givenNoncanonicalPathUuids_thenAuthorizeBeforeRejectingEveryRoute() {
        UUID bot = chatbot();
        UUID model = model();
        UUID config = config(bot, model, true, "protected prompt");
        UUID assignment = assignment(config, tool(server(), "tool"), true);
        String bad = "1-1-1-1-1";
        String root = "/chatbots/" + bot;
        String configs = root + "/configurations";
        String detail = configs + "/" + config;
        String tools = detail + "/tools";
        String configBody = "{\"modelId\":\"" + model + "\",\"prompt\":\"changed\",\"temperature\":1,\"version\":\"v\"}";
        String toolBody = "{\"toolId\":\"" + UUID.randomUUID() + "\"}";
        String[][] cases = {
                { "GET", "/chatbots/" + bad + "/configuration", "reader", "{}" },
                { "GET", "/chatbots/" + bad + "/configurations", "reader", "{}" },
                { "GET", configs + "/" + bad, "reader", "{}" },
                { "POST", "/chatbots/" + bad + "/configurations", "writer", configBody },
                { "PUT", configs + "/" + bad, "writer", configBody },
                { "PUT", configs + "/" + bad + "/activation", "writer", "{}" },
                { "DELETE", configs + "/" + bad, "writer", "{}" },
                { "POST", configs + "/" + bad + "/tools", "writer", toolBody },
                { "PUT", tools + "/" + bad, "writer", "{\"active\":false}" },
                { "DELETE", tools + "/" + bad, "writer", "{}" }
        };
        for (String[] item : cases) {
            HttpMethod method = HttpMethod.valueOf(item[0]);
            String deniedRole = item[2].equals("reader") ? "unprivileged" : "reader";
            client.method(method).uri(item[1]).contentType(MediaType.APPLICATION_JSON).body(item[3])
                    .exchange().expectStatus().isUnauthorized();
            client.method(method).uri(item[1]).header(HttpHeaders.AUTHORIZATION, "Bearer " + deniedRole)
                    .contentType(MediaType.APPLICATION_JSON).body(item[3]).exchange().expectStatus().isForbidden();
            client.method(method).uri(item[1]).header(HttpHeaders.AUTHORIZATION, "Bearer " + item[2])
                    .contentType(MediaType.APPLICATION_JSON).body(item[3]).exchange().expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        }
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, config)).isEqualTo("protected prompt");
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, assignment)).isTrue();
    }

    @Test
    void givenMalformedPathAndBody_thenAuthorizeBeforeValidation() {
        UUID bot = chatbot();
        UUID model = model();
        UUID config = config(bot, model, true, "protected prompt");
        String path = "/chatbots/not-a-uuid/configurations";
        client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body("{").exchange().expectStatus().isUnauthorized();
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer invalid").contentType(MediaType.APPLICATION_JSON)
                .body("{").exchange().expectStatus().isUnauthorized();
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer reader").contentType(MediaType.APPLICATION_JSON)
                .body("{").exchange().expectStatus().isForbidden();
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{").exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("INVALID_INPUT");
        client.get().uri("/chatbots/not-a-uuid/configuration").header(HttpHeaders.AUTHORIZATION, "Bearer unprivileged")
                .exchange().expectStatus().isForbidden();
        client.get().uri("/chatbots/{bot}/configuration", bot).exchange().expectStatus().isUnauthorized();
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, config)).isEqualTo("protected prompt");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config", Integer.class)).isEqualTo(1);
    }

    @Test
    void givenBearerWrites_thenAllowEveryWriteFamilyWithoutCsrfToken() {
        UUID bot = chatbot();
        UUID model = model();
        UUID active = config(bot, model, true, "active");
        UUID inactive = config(bot, model, false, "inactive");
        UUID tool = tool(server(), "tool");
        String path = "/chatbots/" + bot + "/configurations";
        String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"updated\",\"temperature\":1,\"version\":\"v\"}";
        client.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(body).exchange().expectStatus().isCreated();
        client.put().uri(path + "/" + inactive).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(body).exchange().expectStatus().isOk();
        String tools = path + "/" + inactive + "/tools";
        String response = client.post().uri(tools).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"toolId\":\"" + tool + "\"}").exchange().expectStatus().isCreated()
                .expectBody(String.class).returnResult().getResponseBody();
        String assignment = com.jayway.jsonpath.JsonPath.read(response, "$.id");
        client.put().uri(tools + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":false}").exchange().expectStatus().isOk();
        client.delete().uri(tools + "/" + assignment).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNoContent();
        client.put().uri(path + "/" + inactive + "/activation").header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                .exchange().expectStatus().isOk();
        client.delete().uri(path + "/" + active).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNoContent();
    }

    @Test
    void givenMalformedWrites_thenAuthorizeBeforeBindingAcrossEveryRoute() {
        String base = "/chatbots/not-a-uuid/configurations";
        String id = UUID.randomUUID().toString();
        String[] paths = { base, base + "/" + id, base + "/" + id + "/activation", base + "/" + id,
                base + "/" + id + "/tools", base + "/" + id + "/tools/" + id, base + "/" + id + "/tools/" + id };
        HttpMethod[] methods = { HttpMethod.POST, HttpMethod.PUT, HttpMethod.PUT, HttpMethod.DELETE,
                HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE };
        for (int i = 0; i < paths.length; i++) {
            client.method(methods[i]).uri(paths[i]).exchange().expectStatus().isUnauthorized();
            client.method(methods[i]).uri(paths[i]).header(HttpHeaders.AUTHORIZATION, "Bearer invalid").exchange().expectStatus().isUnauthorized();
            client.method(methods[i]).uri(paths[i]).header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isForbidden();
            client.method(methods[i]).uri(paths[i]).header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isBadRequest();
        }
    }

    @Test
    void givenHeadConfigurationRequests_thenRequireReadRoleBeforePathBinding() {
        UUID bot = chatbot();
        UUID model = model();
        UUID config = config(bot, model, true, "protected prompt");
        HeadRequest[] requests = {
                new HeadRequest("/chatbots/" + bot + "/configuration", HttpStatus.OK),
                new HeadRequest("/chatbots/" + bot + "/configurations", HttpStatus.OK),
                new HeadRequest("/chatbots/" + bot + "/configurations/" + config, HttpStatus.OK),
                new HeadRequest("/chatbots/not-a-uuid/configuration", HttpStatus.BAD_REQUEST),
                new HeadRequest("/chatbots/not-a-uuid/configurations", HttpStatus.BAD_REQUEST),
                new HeadRequest("/chatbots/" + bot + "/configurations/1-1-1-1-1", HttpStatus.BAD_REQUEST)
        };
        for (HeadRequest request : requests) {
            client.method(HttpMethod.HEAD).uri(request.path()).exchange().expectStatus().isUnauthorized();
            client.method(HttpMethod.HEAD).uri(request.path()).header(HttpHeaders.AUTHORIZATION, "Bearer unprivileged")
                    .exchange().expectStatus().isForbidden();
            client.method(HttpMethod.HEAD).uri(request.path()).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                    .exchange().expectStatus().isEqualTo(request.expectedStatus().value());
            client.method(HttpMethod.HEAD).uri(request.path()).header(HttpHeaders.AUTHORIZATION, "Bearer writer")
                    .exchange().expectStatus().isEqualTo(request.expectedStatus().value());
        }
    }
}
