package de.muenchen.oss.muchabo.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;

/// An assigned tool and its server, resolved without credentials.
public record ResolvedToolDTO(
        @NotNull UUID toolId,
        @NotNull @Size(max = 100) String name,
        @NotNull UUID serverId,
        @NotNull @Size(max = 100) String serverName,
        @NotNull @Size(max = 255) @Schema(description = "Server address without user-info, query, or fragment") String serverUrl,
        @NotNull Boolean active) {

    /// Excludes URL components that can carry credentials into the bot specification.
    @AssertTrue(message = "server address must not include user-info, query, or fragment")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isServerUrlSafe() {
        if (serverUrl == null) {
            return true;
        }
        try {
            final URI address = URI.create(serverUrl);
            return address.getRawUserInfo() == null && address.getRawQuery() == null && address.getRawFragment() == null;
        } catch (final IllegalArgumentException exception) {
            return false;
        }
    }
}
