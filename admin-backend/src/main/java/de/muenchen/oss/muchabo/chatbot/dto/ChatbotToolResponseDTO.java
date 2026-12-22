package de.muenchen.oss.muchabo.chatbot.dto;

import java.util.UUID;

public record ChatbotToolResponseDTO(UUID id, UUID toolId, String toolName, UUID serverId, boolean active) {
}
