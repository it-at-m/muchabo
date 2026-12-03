package de.muenchen.oss.muchabo.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/// A resolved, unpublished bot configuration and its referenced tools.
@Getter
@Setter
public class BotSpecificationDTO extends BotSpecFields {

    @NotNull
    private UUID id;

    @NotNull
    private UUID modelId;

    @NotNull
    @Size(max = 100)
    private String modelName;

    @NotNull
    private OffsetDateTime createdAt;

    @NotNull
    @Schema(description = "Each toolId may occur only once in a configuration")
    private List<@NotNull @Valid ResolvedToolDTO> tools = List.of();

    /// A resolved tool must not occur more than once in the configuration.
    @AssertTrue(message = "a tool may be assigned only once")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isToolSelectionUnique() {
        return tools == null || hasUniqueToolIds(tools.stream().filter(Objects::nonNull).map(ResolvedToolDTO::toolId)
                .filter(Objects::nonNull).toList());
    }
}
