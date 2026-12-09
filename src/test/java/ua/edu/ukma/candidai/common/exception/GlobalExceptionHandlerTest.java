package ua.edu.ukma.candidai.common.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("handleNotFound should return 404 ProblemDetail with correct fields")
    void givenResourceNotFoundException_handleNotFound_shouldReturn404ProblemDetail() {
        ResourceNotFoundException ex = new ResourceNotFoundException("Vacancy not found with id 123");

        ProblemDetail problem = handler.handleNotFound(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(problem.getTitle()).isEqualTo("Resource Not Found");
        assertThat(problem.getDetail()).isEqualTo("Vacancy not found with id 123");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/not-found"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleDuplicate should return 409 Conflict ProblemDetail with correct fields")
    void givenDuplicateResourceException_handleDuplicate_shouldReturn409ProblemDetail() {
        DuplicateResourceException ex = new DuplicateResourceException("Candidate already applied");

        ProblemDetail problem = handler.handleDuplicate(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getTitle()).isEqualTo("Resource Conflict");
        assertThat(problem.getDetail()).isEqualTo("Candidate already applied");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/conflict"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleInvalidTransition should return 422 ProblemDetail with correct fields")
    void givenInvalidStateTransitionException_handleInvalidTransition_shouldReturn422ProblemDetail() {
        InvalidStateTransitionException ex = new InvalidStateTransitionException("Cannot transition to OFFER");

        ProblemDetail problem = handler.handleInvalidTransition(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT.value());
        assertThat(problem.getTitle()).isEqualTo("Invalid State Transition");
        assertThat(problem.getDetail()).isEqualTo("Cannot transition to OFFER");
        assertThat(problem.getType()).isEqualTo(
                URI.create("https://candidai.ukma.edu.ua/errors/invalid-state-transition")
        );
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleUnreadableMessage should return 400 ProblemDetail with correct fields")
    void givenHttpMessageNotReadableException_handleUnreadableMessage_shouldReturn400ProblemDetail() {
        ProblemDetail problem = handler.handleUnreadableMessage();

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("JSON Parsing Error");
        assertThat(problem.getDetail()).isEqualTo("Malformed request body or unknown properties");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/bad-request"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleValidation should return 400 ProblemDetail with field error map")
    void givenMethodArgumentNotValidException_handleValidation_shouldReturn400WithErrors() throws Exception {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
        bindingResult.addError(new FieldError("target", "email", "must not be blank"));

        MethodParameter parameter = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class), 0
        );
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        ProblemDetail problem = handler.handleValidation(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("Validation Error");
        assertThat(problem.getDetail()).isEqualTo("Input validation failed");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/validation"));
        assertThat(problem.getProperties()).containsKey("errors");
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertThat(errors).containsEntry("email", "must not be blank");
    }

    @Test
    @DisplayName("handleIllegalArgument should return 400 ProblemDetail with correct fields")
    void givenIllegalArgumentException_handleIllegalArgument_shouldReturn400ProblemDetail() {
        IllegalArgumentException ex = new IllegalArgumentException("Filter error");

        ProblemDetail problem = handler.handleIllegalArgument(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("Bad Request");
        assertThat(problem.getDetail()).isEqualTo("Filter error");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/bad-request"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleSecurity should return 403 ProblemDetail with correct fields")
    void givenSecurityException_handleSecurity_shouldReturn403ProblemDetail() {
        SecurityException ex = new SecurityException("Access denied: path traversal attempt");

        ProblemDetail problem = handler.handleSecurity(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(problem.getTitle()).isEqualTo("Access Denied");
        assertThat(problem.getDetail()).isEqualTo("Access denied: path traversal attempt");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/forbidden"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleMaxUploadSize should return 400 Validation Error ProblemDetail")
    void givenMaxUploadSizeExceededException_handleMaxUploadSize_shouldReturn400ValidationProblemDetail() {
        ProblemDetail problem = handler.handleMaxUploadSize();

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("Validation Error");
        assertThat(problem.getDetail()).isEqualTo("Input validation failed");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/validation"));
        assertThat(problem.getProperties()).containsKey("errors");
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertThat(errors).containsEntry("file", "Розмір файлу перевищує ліміт у 10 МБ");
    }

    @Test
    @DisplayName("handleIoError should return 400 Bad Request ProblemDetail")
    void givenUncheckedIoException_handleIoError_shouldReturn400ProblemDetail() {
        UncheckedIOException ex = new UncheckedIOException(new IOException("Stream closed"));

        ProblemDetail problem = handler.handleIoError(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("Bad Request");
        assertThat(problem.getDetail()).contains("Stream closed");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/bad-request"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleIllegalState should return 409 Conflict ProblemDetail")
    void givenIllegalStateException_handleIllegalState_shouldReturn409ProblemDetail() {
        IllegalStateException ex = new IllegalStateException("AI screening is unavailable");

        ProblemDetail problem = handler.handleIllegalState(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getTitle()).isEqualTo("Operation State Error");
        assertThat(problem.getDetail()).isEqualTo("AI screening is unavailable");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/conflict"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleDataIntegrityViolation should return 409 Conflict ProblemDetail")
    void givenDataIntegrityViolation_handleDataIntegrityViolation_shouldReturn409ProblemDetail() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException("unique_email_violation");

        ProblemDetail problem = handler.handleDataIntegrityViolation(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getTitle()).isEqualTo("Data Integrity Conflict");
        assertThat(problem.getType()).isEqualTo(URI.create("https://candidai.ukma.edu.ua/errors/conflict"));
        assertThat(problem.getProperties()).containsKey("timestamp");
    }

    @Test
    @DisplayName("handleInvalidDataAccess should return 400 Bad Request ProblemDetail")
    void givenInvalidDataAccessApiUsage_handleInvalidDataAccess_shouldReturn400ProblemDetail() {
        InvalidDataAccessApiUsageException ex = new InvalidDataAccessApiUsageException("Invalid sort property");

        ProblemDetail problem = handler.handleInvalidDataAccess(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getTitle()).isEqualTo("Bad Request");
        assertThat(problem.getDetail()).isEqualTo("Invalid sort property");
    }

    @Test
    @DisplayName("handleUnexpected should return 500 ProblemDetail for generic exceptions")
    void givenGenericException_handleUnexpected_shouldReturn500ProblemDetail() throws Exception {
        Exception ex = new RuntimeException("Unexpected failure");

        ProblemDetail problem = handler.handleUnexpected(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(problem.getTitle()).isEqualTo("Internal Server Error");
        assertThat(problem.getDetail()).isEqualTo("An unexpected internal error occurred");
    }

    @Test
    @DisplayName("handleTypeMismatch should fall back to generic key when parameter name is null")
    void givenNullNameTypeMismatch_handleTypeMismatch_shouldUseFallbackKey() throws Exception {
        MethodParameter param = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class), 0
        );
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", UUID.class, null, param, new IllegalArgumentException("bad uuid")
        );

        ProblemDetail problem = handler.handleTypeMismatch(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getProperties())
                .containsEntry("errors", Map.of("parameter", "Invalid value: abc"));
    }

    @Test
    @DisplayName("handleUnexpected should rethrow Spring Security AccessDeniedException")
    void givenAccessDeniedException_handleUnexpected_shouldRethrow() {
        AccessDeniedException ex = new AccessDeniedException("Forbidden");

        assertThatThrownBy(() -> handler.handleUnexpected(ex))
                .isSameAs(ex);
    }

    @Test
    @DisplayName("handleUnexpected should rethrow Spring MVC ErrorResponse exceptions")
    void givenErrorResponseException_handleUnexpected_shouldRethrow() {
        HttpRequestMethodNotSupportedException ex = new HttpRequestMethodNotSupportedException("DELETE");

        assertThatThrownBy(() -> handler.handleUnexpected(ex))
                .isSameAs(ex);
    }

    @SuppressWarnings("unused")
    private void dummyMethod(String param) {
        // Intentionally empty: provides a MethodParameter for MethodArgumentNotValidException.
    }
}
