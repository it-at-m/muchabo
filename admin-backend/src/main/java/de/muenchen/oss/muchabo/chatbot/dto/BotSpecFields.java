package de.muenchen.oss.muchabo.chatbot.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.annotation.JsonDeserialize;

/// Configuration fields shared by creation requests and resolved specifications.
@Getter
@Setter
public class BotSpecFields {

    @NotNull
    private String prompt;

    @NotNull
    @JsonDeserialize(using = StrictTemperatureDeserializer.class)
    private Double temperature;

    @NotNull
    @Size(max = 20)
    private String version;

    static boolean hasUniqueToolIds(final List<UUID> toolIds) {
        return new HashSet<>(toolIds).size() == toolIds.size();
    }
}
