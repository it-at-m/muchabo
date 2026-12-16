package de.muenchen.oss.muchabo.chatbot;

import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ConfigurationException;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ErrorCode;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigResponseDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigSummaryDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolResponseDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolUpdateRequestDTO;
import de.muenchen.oss.muchabo.configuration.OpenAPIDocumentationConfiguration;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.beans.PropertyEditorSupport;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/chatbots/{chatbotId}", produces = MediaType.APPLICATION_JSON_VALUE)
@SecurityRequirement(name = OpenAPIDocumentationConfiguration.SECURITY_SCHEME_NAME)
@SuppressWarnings("PMD.AvoidDuplicateLiterals") // OpenAPI annotations repeat HTTP response metadata for each operation.
public class ChatbotConfigController {
    private final ChatbotConfigService service;

    @InitBinder
    public void configureUuidBinding(final WebDataBinder binder) {
        binder.registerCustomEditor(UUID.class, new CanonicalUuidEditor());
    }

    private static final class CanonicalUuidEditor extends PropertyEditorSupport {
        @Override
        public void setAsText(final String text) {
            final UUID parsed = UUID.fromString(text);
            if (!parsed.toString().equalsIgnoreCase(text)) {
                throw new IllegalArgumentException("Invalid UUID");
            }
            setValue(parsed);
        }
    }

    /// Retrieve the chatbot's explicitly selected configuration and all tool assignments.
    ///
    /// @param chatbotId the chatbot UUID
    /// @return the active configuration
    @Operation(summary = "Retrieve the active configuration")
    @ApiResponses(
        {
                @ApiResponse(responseCode = "200", description = "Active configuration"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid chatbot UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Read access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot or active configuration not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Configuration retrieval failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                )
        }
    )
    @GetMapping("/configuration")
    public ChatbotConfigResponseDTO getActive(@PathVariable("chatbotId") final UUID chatbotId) {
        try {
            return service.getActive(chatbotId);
        } catch (ConfigurationException | AccessDeniedException | AuthenticationException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new ConfigurationException(ErrorCode.CONFIGURATION_RETRIEVAL_FAILED, exception);
        }
    }

    /// List all configurations in creation-time and UUID order.
    @GetMapping("/configurations")
    @ApiResponses(
        { @ApiResponse(responseCode = "200", description = "Configuration summaries"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Read access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Retrieval failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    public List<ChatbotConfigSummaryDTO> list(@PathVariable("chatbotId") final UUID chatbotId) {
        return service.list(chatbotId);
    }

    /// Retrieve a configuration belonging to the chatbot.
    @GetMapping("/configurations/{configId}")
    @ApiResponses(
        { @ApiResponse(responseCode = "200", description = "Configuration detail"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Read access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot or configuration not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Retrieval failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    public ChatbotConfigResponseDTO detail(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId) {
        return service.getDetail(chatbotId, configId);
    }

    /// Create an inactive configuration using an existing model.
    @PostMapping("/configurations")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponses(
        { @ApiResponse(responseCode = "201", description = "Configuration created"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid request or model",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    public ChatbotConfigResponseDTO create(@PathVariable("chatbotId") final UUID chatbotId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = ChatbotConfigRequestDTO.class))
            ) @RequestBody final String body) {
        return service.create(chatbotId, body);
    }

    /// Replace the editable fields of an existing configuration.
    @PutMapping("/configurations/{configId}")
    // CPD-OFF: Response metadata must be repeated for each OpenAPI operation.
    @ApiResponses(
        { @ApiResponse(responseCode = "200", description = "Configuration updated"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid request or model",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot or configuration not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    // CPD-ON
    public ChatbotConfigResponseDTO update(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = ChatbotConfigRequestDTO.class))
            ) @RequestBody final String body) {
        return service.update(chatbotId, configId, body);
    }

    /// Atomically select an existing configuration.
    @PutMapping("/configurations/{configId}/activation")
    // CPD-OFF: Response metadata must be repeated for each OpenAPI operation.
    @ApiResponses(
        { @ApiResponse(responseCode = "200", description = "Active configuration"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot or configuration not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    // CPD-ON
    public ChatbotConfigResponseDTO activate(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId) {
        return service.activate(chatbotId, configId);
    }

    /// Delete an inactive configuration and its assignments.
    @DeleteMapping("/configurations/{configId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponses(
        { @ApiResponse(responseCode = "204", description = "Configuration deleted"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot or configuration not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "409", description = "Active configuration cannot be deleted",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    public void delete(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId) {
        service.delete(chatbotId, configId);
    }

    /// Assign an existing tool to a configuration.
    @PostMapping("/configurations/{configId}/tools")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponses(
        { @ApiResponse(responseCode = "201", description = "Active assignment created"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid request",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "415", description = "Unsupported media type",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot, configuration or tool not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "409", description = "Tool already assigned",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    public ChatbotToolResponseDTO assignTool(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) final String contentType,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = ChatbotToolCreateRequestDTO.class))
            ) @RequestBody final String body) throws HttpMediaTypeNotSupportedException {
        return service.assignTool(chatbotId, configId, contentType, body);
    }

    /// Change the active state of a tool assignment.
    @PutMapping("/configurations/{configId}/tools/{assignmentId}")
    // CPD-OFF: Response metadata must be repeated for each OpenAPI operation.
    @ApiResponses(
        { @ApiResponse(responseCode = "200", description = "Assignment updated"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid request",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "415", description = "Unsupported media type",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot, configuration or assignment not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    // CPD-ON
    public ChatbotToolResponseDTO updateTool(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId, @PathVariable("assignmentId") final UUID assignmentId,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) final String contentType,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = ChatbotToolUpdateRequestDTO.class))
            ) @RequestBody final String body) throws HttpMediaTypeNotSupportedException {
        return service.updateTool(chatbotId, configId, assignmentId, contentType, body);
    }

    /// Remove a tool assignment without deleting the tool.
    @DeleteMapping("/configurations/{configId}/tools/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    // CPD-OFF: Response metadata must be repeated for each OpenAPI operation.
    @ApiResponses(
        { @ApiResponse(responseCode = "204", description = "Assignment removed"),
                @ApiResponse(
                        responseCode = "400", description = "Invalid UUID",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
                @ApiResponse(responseCode = "403", description = "Write access required", content = @Content),
                @ApiResponse(
                        responseCode = "404", description = "Chatbot, configuration or assignment not found",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ),
                @ApiResponse(
                        responseCode = "500", description = "Request failed",
                        content = @Content(schema = @Schema(implementation = ChatbotConfigExceptionHandler.ErrorResponse.class))
                ) }
    )
    // CPD-ON
    public void deleteTool(@PathVariable("chatbotId") final UUID chatbotId,
            @PathVariable("configId") final UUID configId, @PathVariable("assignmentId") final UUID assignmentId) {
        service.deleteTool(chatbotId, configId, assignmentId);
    }
}
