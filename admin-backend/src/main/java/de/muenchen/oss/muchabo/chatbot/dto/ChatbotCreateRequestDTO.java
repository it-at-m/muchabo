package de.muenchen.oss.muchabo.chatbot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/// A chatbot and its initial configuration.
public record ChatbotCreateRequestDTO(
        @NotNull @Size(max = 100) String name,
        @NotNull @Valid ChatbotConfigurationDTO configuration) {
}
