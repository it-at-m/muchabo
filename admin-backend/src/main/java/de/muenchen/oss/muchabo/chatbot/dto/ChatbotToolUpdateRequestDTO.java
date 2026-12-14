package de.muenchen.oss.muchabo.chatbot.dto;

import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ConfigurationException;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.InputProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = { "active" })
public record ChatbotToolUpdateRequestDTO(boolean active) {
    private static final String FIELD = "active";

    public static ChatbotToolUpdateRequestDTO parse(final JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1 || !body.hasNonNull(FIELD) || !body.get(FIELD).isBoolean()) {
            throw new ConfigurationException(InputProblem.TOOL_ACTIVE);
        }
        return new ChatbotToolUpdateRequestDTO(body.get(FIELD).booleanValue());
    }
}
