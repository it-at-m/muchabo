package de.muenchen.oss.muchabo.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/// An existing tool and its configuration-scoped active state.
@Getter
@Setter
public class ChatbotToolRequestDTO {

    @NotNull
    private UUID toolId;

    @NotNull
    @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, defaultValue = "true")
    private Boolean active = true;

    /// Keeps omission distinct from an explicitly invalid null state.
    @JsonSetter(value = "active", nulls = Nulls.FAIL)
    public void setActive(final Boolean active) {
        this.active = active;
    }
}
