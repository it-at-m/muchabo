package de.muenchen.oss.muchabo.chatbot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/// A chatbot and its recorded configurations.
public record ChatbotResponseDTO(
        @NotNull UUID id,
        @NotNull @Size(max = 100) String name,
        @NotNull List<@NotNull @Valid BotSpecificationDTO> configurations) {
}
