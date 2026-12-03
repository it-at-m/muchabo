package de.muenchen.oss.muchabo.chatbot.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/// Rejects string-to-number coercion at the configuration input boundary.
public class StrictTemperatureDeserializer extends ValueDeserializer<Double> {

    @Override
    public Double deserialize(final JsonParser parser, final DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) && !parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
            return context.reportInputMismatch(Double.class, "temperature must be a JSON number");
        }
        return parser.getDoubleValue();
    }
}
