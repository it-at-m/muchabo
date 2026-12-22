package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class ChatbotConfigOpenApiContractTest extends ChatbotConfigTestSupport {
    private static final String ROOT = "/chatbots/{chatbotId}";
    private static final String COLLECTION = ROOT + "/configurations";
    private static final String DETAIL = COLLECTION + "/{configId}";
    private static final String TOOLS = DETAIL + "/tools";

    @Test
    void givenGeneratedOpenApi_thenDocumentAllOperationsSecurityAndErrors() {
        JsonNode spec = openApi();
        JsonNode paths = spec.get("paths");
        checkOperation(paths, ROOT + "/configuration", "get", "200", "ChatbotConfigResponseDTO", false);
        checkOperation(paths, COLLECTION, "get", "200", "ChatbotConfigSummaryDTO", true);
        checkOperation(paths, COLLECTION, "post", "201", "ChatbotConfigResponseDTO", false);
        checkOperation(paths, DETAIL, "get", "200", "ChatbotConfigResponseDTO", false);
        checkOperation(paths, DETAIL, "put", "200", "ChatbotConfigResponseDTO", false);
        checkOperation(paths, DETAIL, "delete", "204", null, false);
        checkOperation(paths, DETAIL + "/activation", "put", "200", "ChatbotConfigResponseDTO", false);
        checkOperation(paths, TOOLS, "post", "201", "ChatbotToolResponseDTO", false);
        checkOperation(paths, TOOLS + "/{assignmentId}", "put", "200", "ChatbotToolResponseDTO", false);
        checkOperation(paths, TOOLS + "/{assignmentId}", "delete", "204", null, false);
        assertError(paths.path(TOOLS).path("post"), "415");
        assertError(paths.path(TOOLS + "/{assignmentId}").path("put"), "415");
        assertNoContentTypeHeader(paths.path(TOOLS).path("post"));
        assertNoContentTypeHeader(paths.path(TOOLS + "/{assignmentId}").path("put"));
        for (String[] operation : new String[][] { { DETAIL, "delete" }, { TOOLS, "post" } }) {
            assertError(paths.get(operation[0]).get(operation[1]), "409");
        }
        assertThat(spec.at("/components/securitySchemes/bearerAuth/type").asString()).isEqualTo("http");
        assertThat(spec.at("/components/securitySchemes/bearerAuth/scheme").asString()).isEqualTo("bearer");
    }

    @Test
    void givenGeneratedOpenApi_thenDocumentStrictRequestsAndDetails() {
        JsonNode spec = openApi();
        JsonNode schemas = spec.at("/components/schemas");
        JsonNode request = schemas.get("ChatbotConfigRequestDTO");
        assertRequired(request, "modelId", "prompt", "temperature", "version");
        assertThat(request.get("additionalProperties").booleanValue()).isFalse();
        assertThat(request.at("/properties/version/maxLength").intValue()).isEqualTo(20);
        assertThat(request.at("/properties/temperature/type").asString()).isEqualTo("number");
        assertRequired(schemas.get("ChatbotToolCreateRequestDTO"), "toolId");
        assertRequired(schemas.get("ChatbotToolUpdateRequestDTO"), "active");
        assertThat(schemas.at("/ChatbotToolCreateRequestDTO/additionalProperties").booleanValue()).isFalse();
        assertThat(schemas.at("/ChatbotToolUpdateRequestDTO/additionalProperties").booleanValue()).isFalse();
        JsonNode detail = schemas.get("ChatbotConfigResponseDTO").get("properties");
        for (String field : List.of("id", "chatbotId", "model", "prompt", "temperature", "version", "createdAt", "active", "tools")) {
            assertThat(detail.has(field)).as(field).isTrue();
        }
        assertThat(schemas.at("/ModelDTO/properties/modelName/type").asString()).isEqualTo("string");
        JsonNode tool = schemas.get("ChatbotToolResponseDTO").get("properties");
        for (String field : List.of("id", "toolId", "toolName", "serverId", "active")) {
            assertThat(tool.has(field)).as(field).isTrue();
        }
        JsonNode paths = spec.get("paths");
        checkRequest(paths, COLLECTION, "post", "ChatbotConfigRequestDTO");
        checkRequest(paths, DETAIL, "put", "ChatbotConfigRequestDTO");
        checkRequest(paths, TOOLS, "post", "ChatbotToolCreateRequestDTO");
        checkRequest(paths, TOOLS + "/{assignmentId}", "put", "ChatbotToolUpdateRequestDTO");
    }

    private JsonNode openApi() {
        String document = client.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        return JsonMapper.builder().build().readTree(document);
    }

    private void checkOperation(final JsonNode paths, final String path, final String method, final String success,
            final String responseType, final boolean array) {
        JsonNode operation = paths.path(path).path(method);
        assertThat(operation.isObject()).as(method + " " + path).isTrue();
        assertThat(operation.at("/security/0/bearerAuth").isArray()).as(method + " " + path).isTrue();
        JsonNode response = operation.path("responses").path(success);
        assertThat(response.isObject()).as(success + " " + path).isTrue();
        if (responseType != null) {
            JsonNode schema = response.at("/content/application~1json/schema");
            if (array) {
                assertThat(schema.path("type").asString()).isEqualTo("array");
                schema = schema.path("items");
            }
            assertThat(schema.path("$ref").asString()).isEqualTo("#/components/schemas/" + responseType);
        } else {
            assertThat(response.has("content")).isFalse();
        }
        for (String status : List.of("400", "404", "500")) {
            assertError(operation, status);
        }
        assertThat(operation.path("responses").has("401")).isTrue();
        assertThat(operation.path("responses").has("403")).isTrue();
    }

    private void assertNoContentTypeHeader(final JsonNode operation) {
        assertThat(operation.path("parameters").values().stream()
                .map(parameter -> parameter.path("name").asString()).toList()).doesNotContain("Content-Type");
    }

    private void assertError(final JsonNode operation, final String status) {
        assertThat(operation.path("responses").path(status).at("/content/application~1json/schema/$ref").asString())
                .as("HTTP " + status).isEqualTo("#/components/schemas/ErrorResponse");
    }

    private void checkRequest(final JsonNode paths, final String path, final String method, final String schema) {
        JsonNode body = paths.path(path).path(method).path("requestBody");
        assertThat(body.path("required").booleanValue()).isTrue();
        assertThat(body.at("/content/application~1json/schema/$ref").asString()).isEqualTo("#/components/schemas/" + schema);
    }

    private void assertRequired(final JsonNode schema, final String... fields) {
        assertThat(schema).isNotNull();
        assertThat(schema.path("required").values().stream().map(JsonNode::asString).toList()).containsExactlyInAnyOrder(fields);
    }
}
