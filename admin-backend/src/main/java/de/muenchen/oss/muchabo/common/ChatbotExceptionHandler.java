package de.muenchen.oss.muchabo.common;

import de.muenchen.oss.muchabo.chatbot.ChatbotController;
import jakarta.persistence.PersistenceException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;

/// Produces safe, field-oriented responses for administrative chatbot requests.
@RestControllerAdvice(assignableTypes = ChatbotController.class)
@Slf4j
public class ChatbotExceptionHandler {

    private static final Set<String> REQUEST_FIELDS = Set.of("name", "configuration", "modelId", "prompt", "temperature", "version", "tools", "toolId", "active");

    /// Reports validation fields without echoing rejected values.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> invalidRequest(final MethodArgumentNotValidException exception) {
        final List<String> fields = exception.getBindingResult().getFieldErrors().stream().map(FieldError::getField)
                .map(field -> field.endsWith("toolSelectionUnique") ? "configuration.tools" : field)
                .distinct().sorted().toList();
        return badRequest(fields.isEmpty() ? List.of("request") : fields);
    }

    /// Reports a safe path for malformed or incorrectly typed JSON.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> unreadableRequest(final HttpMessageNotReadableException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof JacksonException jackson) {
                final String field = jackson.getPath().stream().map(JacksonException.Reference::getPropertyName)
                        .filter(Objects::nonNull).filter(REQUEST_FIELDS::contains)
                        .reduce((left, right) -> left + "." + right).orElse("request");
                return badRequest(List.of(field));
            }
            cause = cause.getCause();
        }
        return badRequest(List.of("request"));
    }

    /// Reports safe reference and not-found errors without exposing the supplied identifier.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> statusError(final ResponseStatusException exception) {
        if (exception.getStatusCode().value() == HttpStatus.BAD_REQUEST.value()) {
            return badRequest("configuration.modelId".equals(exception.getReason()) || "configuration.tools".equals(exception.getReason())
                    ? List.of(exception.getReason()) : List.of("request"));
        }
        if (exception.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Chatbot not found"));
        }
        return ResponseEntity.status(exception.getStatusCode())
                .body(ProblemDetail.forStatusAndDetail(exception.getStatusCode(), "Request could not be completed"));
    }

    /// Reports rejected resolved specifications without exposing their values.
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> invalidSpecification(final ConstraintViolationException exception) {
        final boolean invalidTools = exception.getConstraintViolations().stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().startsWith("tools"));
        return badRequest(List.of(invalidTools ? "configuration.tools" : "configuration"));
    }

    /// Reports unavailable validation without disclosing internal diagnostics.
    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ProblemDetail> validationFailure(final ValidationException exception) {
        log.error("Chatbot configuration validation failed");
        return serverError();
    }

    /// Reports persistence failures after transaction rollback without logging SQL values.
    @ExceptionHandler({ DataAccessException.class, PersistenceException.class, TransactionException.class })
    public ResponseEntity<ProblemDetail> persistenceFailure(final Exception exception) {
        Throwable cause = exception;
        while (cause != null && !(cause instanceof SQLException)) {
            cause = cause.getCause();
        }
        log.error("Chatbot persistence failed; SQL state {}", cause instanceof SQLException sql ? sql.getSQLState() : "unavailable");
        return serverError();
    }

    private static ResponseEntity<ProblemDetail> serverError() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Chatbot request could not be completed"));
    }

    private static ResponseEntity<ProblemDetail> badRequest(final List<String> fields) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid chatbot request");
        problem.setProperty("fields", fields);
        return ResponseEntity.badRequest().body(problem);
    }
}
