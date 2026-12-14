package de.muenchen.oss.muchabo.chatbot.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ChatbotConfigResponseDTO(UUID id, UUID chatbotId, ModelDTO model, String prompt, Double temperature,
        String version, OffsetDateTime createdAt, boolean active, List<ChatbotToolResponseDTO> tools) {

    public ChatbotConfigResponseDTO {
        tools = List.copyOf(tools);
    }

    @Override
    public List<ChatbotToolResponseDTO> tools() {
        return List.copyOf(tools);
    }

    public record ModelDTO(UUID id, String modelName) {
    }
}
