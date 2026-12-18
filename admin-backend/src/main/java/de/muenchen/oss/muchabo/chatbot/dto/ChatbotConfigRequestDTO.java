package de.muenchen.oss.muchabo.chatbot.dto;

import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ConfigurationException;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ErrorCode;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.InputProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Schema(
        additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = { "modelId", "prompt", "temperature", "version" }
)
public record ChatbotConfigRequestDTO(UUID modelId, String prompt,
        @Schema(description = "Finite JSON number; no additional range is imposed") Double temperature,
        @Schema(maxLength = 20) String version) {
    private static final String MODEL_ID = "modelId";
    private static final String PROMPT = "prompt";
    private static final String TEMPERATURE = "temperature";
    private static final String VERSION = "version";
    private static final char NUL_CHARACTER = '\0';
    private static final Map<String, InputProblem> FIELDS = Map.of(MODEL_ID, InputProblem.MODEL_ID,
            PROMPT, InputProblem.PROMPT, TEMPERATURE, InputProblem.TEMPERATURE, VERSION, InputProblem.VERSION);
    private static final JsonMapper PRECISE_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    public static JsonNode readTree(final String body) {
        try {
            return PRECISE_MAPPER.readTree(body);
        } catch (JacksonException | NumberFormatException exception) {
            throw new ConfigurationException(ErrorCode.INVALID_INPUT, exception);
        }
    }

    public static ChatbotConfigRequestDTO parse(final JsonNode body) {
        requireFields(body);
        final JsonNode model = body.get(MODEL_ID);
        final JsonNode prompt = body.get(PROMPT);
        final JsonNode temperature = body.get(TEMPERATURE);
        final JsonNode version = body.get(VERSION);
        validateValues(model, prompt, temperature, version);
        return new ChatbotConfigRequestDTO(parseUuid(model.asString()), prompt.asString(), temperature.decimalValue().doubleValue(), version.asString());
    }

    private static void requireFields(final JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new ConfigurationException(InputProblem.CONFIG_FIELDS);
        }
        for (final Map.Entry<String, InputProblem> entry : FIELDS.entrySet()) {
            if (!body.hasNonNull(entry.getKey())) {
                throw new ConfigurationException(entry.getValue());
            }
        }
        if (body.size() != FIELDS.size()) {
            throw new ConfigurationException(InputProblem.CONFIG_FIELDS);
        }
    }

    private static void validateValues(final JsonNode model, final JsonNode prompt, final JsonNode temperature, final JsonNode version) {
        if (!model.isString()) {
            throw new ConfigurationException(InputProblem.MODEL_ID);
        }
        if (!prompt.isString()) {
            throw new ConfigurationException(InputProblem.PROMPT);
        }
        if (!isValidWritableText(prompt.asString())) {
            throw new ConfigurationException(InputProblem.PROMPT);
        }
        validateTemperature(temperature);
        validateVersion(version);
    }

    private static void validateTemperature(final JsonNode temperature) {
        if (!temperature.isNumber()) {
            throw new ConfigurationException(InputProblem.TEMPERATURE);
        }
        final BigDecimal decimal = temperature.decimalValue();
        final double value = decimal.doubleValue();
        if (!Double.isFinite(value) || (value == 0.0 && decimal.signum() != 0)) {
            throw new ConfigurationException(InputProblem.TEMPERATURE);
        }
    }

    private static void validateVersion(final JsonNode version) {
        if (!version.isString() || !isValidWritableText(version.asString())
                || version.asString().codePointCount(0, version.asString().length()) > 20) {
            throw new ConfigurationException(InputProblem.VERSION);
        }
    }

    private static boolean isValidWritableText(final String value) {
        int i = 0;
        while (i < value.length()) {
            final char current = value.charAt(i);
            if (current == NUL_CHARACTER) {
                return false;
            }
            if (Character.isHighSurrogate(current)) {
                if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(i + 1))) {
                    return false;
                }
                i += 2;
            } else if (Character.isLowSurrogate(current)) {
                return false;
            } else {
                i++;
            }
        }
        return true;
    }

    private static UUID parseUuid(final String modelId) {
        final UUID parsedId;
        try {
            parsedId = UUID.fromString(modelId);
        } catch (IllegalArgumentException exception) {
            throw new ConfigurationException(InputProblem.MODEL_ID, exception);
        }
        if (!parsedId.toString().equalsIgnoreCase(modelId)) {
            throw new ConfigurationException(InputProblem.MODEL_ID);
        }
        return parsedId;
    }
}
