package de.muenchen.oss.muchabo.chatbot.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ChatbotConfigSummaryDTO(UUID id, String version, OffsetDateTime createdAt, boolean active) {
}
