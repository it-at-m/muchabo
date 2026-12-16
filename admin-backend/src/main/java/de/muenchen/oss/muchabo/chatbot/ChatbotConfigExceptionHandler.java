package de.muenchen.oss.muchabo.chatbot;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(basePackageClasses = Chatbot.class)
@Slf4j
public class ChatbotConfigExceptionHandler {

    public enum ErrorCode {
        INVALID_INPUT(HttpStatus.BAD_REQUEST, "Provide valid JSON, valid UUIDs and the required fields."),
        CHATBOT_NOT_FOUND(HttpStatus.NOT_FOUND, "Chatbot not found."),
        ACTIVE_CONFIGURATION_NOT_FOUND(HttpStatus.NOT_FOUND, "No active configuration is selected."),
        CONFIGURATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Configuration not found for this chatbot."),
        TOOL_NOT_FOUND(HttpStatus.NOT_FOUND, "Tool not found."),
        ASSIGNMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Assignment not found for this configuration."),
        ACTIVE_CONFIGURATION_DELETE_FORBIDDEN(HttpStatus.CONFLICT, "Activate another configuration before deleting this one."),
        TOOL_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "This tool is already assigned to the configuration."),
        UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the request body as JSON."),
        CONFIGURATION_RETRIEVAL_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "Configuration could not be retrieved."),
        INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "The request could not be completed.");

        private final HttpStatus status;
        private final String message;

        ErrorCode(final HttpStatus status, final String message) {
            this.status = status;
            this.message = message;
        }
    }

    public enum InputProblem {
        CONFIG_FIELDS("Provide only modelId, prompt, temperature and version in a JSON object."),
        MODEL_ID("Provide modelId as the UUID of an existing model."),
        PROMPT("Provide prompt as a non-null string; it may be empty."),
        TEMPERATURE("Provide temperature as a finite JSON number representable as a Double."),
        VERSION("Provide version as a string of at most 20 characters; it may be empty."),
        TOOL_ID("Provide toolId as a non-null tool UUID and no other fields."),
        TOOL_ACTIVE("Provide active as a non-null boolean and no other fields.");

        private final String message;

        InputProblem(final String message) {
            this.message = message;
        }
    }

    public record ErrorResponse(String code, String message) {
    }

    public static class ConfigurationException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final ErrorCode code;

        public ConfigurationException(final ErrorCode code) {
            super(code.message);
            this.code = code;
        }

        public ConfigurationException(final ErrorCode code, final Throwable cause) {
            super(code.message, cause);
            this.code = code;
        }

        public ConfigurationException(final InputProblem problem) {
            super(problem.message);
            this.code = ErrorCode.INVALID_INPUT;
        }

        public ConfigurationException(final InputProblem problem, final Throwable cause) {
            super(problem.message, cause);
            this.code = ErrorCode.INVALID_INPUT;
        }
    }

    @ExceptionHandler(ConfigurationException.class)
    public ResponseEntity<ErrorResponse> configurationError(final ConfigurationException exception) {
        if (exception.code.status.is5xxServerError()) {
            log.error("Chatbot configuration request failed with code " + exception.code, exception);
        }
        return ResponseEntity.status(exception.code.status)
                .body(new ErrorResponse(exception.code.name(), exception.getMessage()));
    }

    @ExceptionHandler(
        { HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
                MethodArgumentTypeMismatchException.class }
    )
    public ResponseEntity<ErrorResponse> invalidInput() {
        return response(ErrorCode.INVALID_INPUT);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> unsupportedMediaType() {
        return response(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void accessDenied(final AccessDeniedException exception) {
        throw exception;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpectedError(final Exception exception) {
        log.error("Unexpected chatbot configuration request failure", exception);
        return response(ErrorCode.INTERNAL_ERROR);
    }

    private ResponseEntity<ErrorResponse> response(final ErrorCode code) {
        return ResponseEntity.status(code.status).body(new ErrorResponse(code.name(), code.message));
    }
}
