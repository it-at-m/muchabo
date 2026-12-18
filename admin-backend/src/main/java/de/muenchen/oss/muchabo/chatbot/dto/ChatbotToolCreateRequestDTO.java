package de.muenchen.oss.muchabo.chatbot.dto;

import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ConfigurationException;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.InputProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = { "toolId" })
public record ChatbotToolCreateRequestDTO(UUID toolId) {
    private static final String FIELD = "toolId";

    public static ChatbotToolCreateRequestDTO parse(final JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1 || !body.hasNonNull(FIELD) || !body.get(FIELD).isString()) {
            throw new ConfigurationException(InputProblem.TOOL_ID);
        }
        return new ChatbotToolCreateRequestDTO(parseUuid(body.get(FIELD).asString()));
    }

    private static UUID parseUuid(final String value) {
        final UUID id;
        try {
            id = UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new ConfigurationException(InputProblem.TOOL_ID, exception);
        }
        if (!id.toString().equalsIgnoreCase(value)) {
            throw new ConfigurationException(InputProblem.TOOL_ID);
        }
        return id;
    }
}
