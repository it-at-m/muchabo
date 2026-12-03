package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.chatbot.dto.ChatbotCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotMapper;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.json.JsonMapper;

class ChatbotMapperTest {

    private static final String REQUEST = """
            {"name":"Example","configuration":{"modelId":"00000000-0000-4000-8000-000000000001",
            "prompt":"Example prompt","temperature":0.7,"version":"v1"}}
            """;

    @Test
    void givenRequest_thenGeneratedMapperPreservesValuesWithoutGeneratedFields() throws Exception {
        final ChatbotCreateRequestDTO request = JsonMapper.builder().build().readValue(REQUEST, ChatbotCreateRequestDTO.class);
        final ChatbotMapper mapper = Mappers.getMapper(ChatbotMapper.class);

        final Chatbot chatbot = mapper.toChatbot(request);
        final ChatbotConfig config = mapper.toChatbotConfig(request.configuration());

        assertThat(mapper.getClass().getName()).endsWith("Impl");
        assertThat(chatbot.getName()).isEqualTo("Example");
        assertThat(chatbot.getId()).isNull();
        assertThat(config.getPrompt()).isEqualTo("Example prompt");
        assertThat(config.getTemperature()).isEqualTo(0.7);
        assertThat(config.getVersion()).isEqualTo("v1");
        assertThat(config.getId()).isNull();
        assertThat(config.getCreatedAt()).isNull();
        assertThat(config.getChatbotTools()).isEmpty();
        assertThat(mapper.toChatbotConfig(null)).isNull();
    }
}
