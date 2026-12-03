package de.muenchen.oss.muchabo.chatbot;

import de.muenchen.oss.muchabo.chatbot.dto.ChatbotCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotResponseDTO;
import de.muenchen.oss.muchabo.configuration.OpenAPIDocumentationConfiguration;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/// Administrative creation and retrieval of chatbot configurations.
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/chatbots", produces = MediaType.APPLICATION_JSON_VALUE)
@SecurityRequirement(name = OpenAPIDocumentationConfiguration.SECURITY_SCHEME_NAME)
public class ChatbotController {

    private final ChatbotService service;

    /// Creates a chatbot and its initial configuration.
    @Operation(summary = "Create a chatbot with its initial configuration")
    @ApiResponse(responseCode = "201", description = "Chatbot and configuration created")
    @ApiResponse(responseCode = "400", description = "Invalid configuration or reference; fields identifies invalid inputs",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content)
    @ApiResponse(responseCode = "403", description = "Administrative write permission required", content = @Content)
    @ApiResponse(responseCode = "500", description = "Creation could not be completed",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ChatbotResponseDTO create(@Valid @RequestBody final ChatbotCreateRequestDTO request) {
        return service.create(request);
    }

    /// Retrieves a chatbot and all of its recorded configurations.
    @Operation(summary = "Retrieve a chatbot and its configurations")
    @ApiResponse(responseCode = "200", description = "Chatbot found")
    @ApiResponse(responseCode = "400", description = "Stored configuration contains an invalid tool reference",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content)
    @ApiResponse(responseCode = "403", description = "Administrative read permission required", content = @Content)
    @ApiResponse(responseCode = "404", description = "Chatbot not found",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{chatbotId}")
    public ChatbotResponseDTO get(@PathVariable final UUID chatbotId) {
        return service.get(chatbotId);
    }
}
