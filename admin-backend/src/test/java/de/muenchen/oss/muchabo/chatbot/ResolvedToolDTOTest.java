package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.oss.muchabo.chatbot.dto.ResolvedToolDTO;
import de.muenchen.oss.muchabo.chatbot.dto.BotSpecificationDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.UUID;
import java.util.List;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class ResolvedToolDTOTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void givenAddressWithoutCredentials_thenItIsAccepted() {
        assertThat(validator.validate(tool("https://example.invalid/mcp"))).isEmpty();
    }

    @Test
    void givenCredentialBearingOrUninspectableAddress_thenItIsRejectedWithoutEchoingIt() {
        for (final String address : new String[] {
                "https://user:secret@example.invalid/mcp",
                "https://example.invalid/mcp?token=secret",
                "https://example.invalid/mcp#secret",
                "https://example.invalid/invalid path"
        }) {
            final var violations = validator.validate(tool(address));
            assertThat(violations).isNotEmpty();
            assertThat(violations).allSatisfy(violation -> assertThat(violation.getMessage()).doesNotContain(address, "secret"));
        }
    }

    @Test
    void givenRepeatedResolvedTool_thenConfigurationIsRejected() {
        final var config = new BotSpecificationDTO();
        config.setId(UUID.fromString("00000000-0000-4000-8000-000000000005"));
        config.setModelId(UUID.fromString("00000000-0000-4000-8000-000000000001"));
        config.setModelName("example-model");
        config.setPrompt("Example");
        config.setTemperature(0.7);
        config.setVersion("v1");
        config.setCreatedAt(OffsetDateTime.parse("2026-12-01T00:00:00Z"));
        final ResolvedToolDTO assigned = tool("https://example.invalid/mcp");
        config.setTools(List.of(assigned, assigned));

        assertThat(validator.validate(config)).anySatisfy(violation ->
                assertThat(violation.getMessage()).isEqualTo("a tool may be assigned only once"));
    }

    private static ResolvedToolDTO tool(final String address) {
        return new ResolvedToolDTO(UUID.fromString("00000000-0000-4000-8000-000000000003"), "search",
                UUID.fromString("00000000-0000-4000-8000-000000000002"), "example-server", address, true);
    }
}
