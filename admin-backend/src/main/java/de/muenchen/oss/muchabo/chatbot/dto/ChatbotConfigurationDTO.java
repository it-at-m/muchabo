package de.muenchen.oss.muchabo.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/// Configuration submitted when creating a chatbot.
@Getter
@Setter
public class ChatbotConfigurationDTO extends BotSpecFields {

    @NotNull
    private UUID modelId;

    @NotNull
    @Schema(description = "Each toolId may occur only once; omitted active states default to true",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<@NotNull @Valid ChatbotToolRequestDTO> tools = List.of();

    /// Keeps omitted tools distinct from an explicitly invalid null list.
    @JsonSetter(value = "tools", nulls = Nulls.FAIL, contentNulls = Nulls.FAIL)
    public void setTools(final List<ChatbotToolRequestDTO> tools) {
        this.tools = tools;
    }

    /// A tool may be assigned at most once, regardless of its active state.
    @AssertTrue(message = "a tool may be assigned only once")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isToolSelectionUnique() {
        if (tools == null) {
            return true;
        }
        return hasUniqueToolIds(tools.stream().filter(Objects::nonNull).map(ChatbotToolRequestDTO::getToolId)
                .filter(Objects::nonNull).toList());
    }
}
