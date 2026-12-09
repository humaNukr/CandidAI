package ua.edu.ukma.candidai.common.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Translates exceptions thrown by REST controllers into RFC 9457 {@link ProblemDetail} responses.
 *
 * <p>Two advices split the error handling: API clients (JSON) need a machine-readable body, while browser
 * pages need an HTML error view ({@link WebExceptionAdvice}). This one is limited to {@code @RestController}
 * beans via {@code annotations = RestController.class} and ordered first; within an advice Spring picks the
 * handler with the closest matching exception type, so {@code Exception.class} is only the last resort.
 * Errors raised in the security filter chain (401/403) never reach here; they are rendered by
 * ProblemDetailAuthenticationEntryPoint / ProblemDetailAccessDeniedHandler.
 */
@Slf4j
// Higher precedence than WebExceptionAdvice so @RestController errors return RFC 9457 ProblemDetail.
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler {

    private static final String ERROR_TYPE_BASE_URI = "https://candidai.ukma.edu.ua/errors/";
    private static final String TIMESTAMP = "timestamp";
    private static final String TYPE_BAD_REQUEST = "bad-request";
    private static final String TYPE_CONFLICT = "conflict";

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Resource Not Found", "not-found", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        return buildValidationProblemDetail(errors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ProblemDetail handleMethodValidation(HandlerMethodValidationException ex) {
        Map<String, String> errors = new HashMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String paramName = result.getMethodParameter().getParameterName();
            String key = paramName != null ? paramName : "parameter";
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.putIfAbsent(key, error.getDefaultMessage());
            }
        }
        return buildValidationProblemDetail(errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> errors = new HashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath().toString();
            // Strip bean/method prefix from Jakarta property paths (e.g. "method.param" -> "param").
            int dotIndex = path.lastIndexOf('.');
            String key = dotIndex >= 0 ? path.substring(dotIndex + 1) : path;
            errors.putIfAbsent(key, violation.getMessage());
        }
        return buildValidationProblemDetail(errors);
    }

    // The message names the 10 MB business limit (enforced by @ValidResumeFile / @ValidImageFile), although
    // this exception itself is thrown by the container only above spring.servlet.multipart.max-file-size (12 MB).
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSize() {
        return buildValidationProblemDetail(Map.of("file", "Розмір файлу перевищує ліміт у 10 МБ"));
    }

    @ExceptionHandler(UncheckedIOException.class)
    public ProblemDetail handleIoError(UncheckedIOException ex) {
        return buildBadRequest(ex.getMessage() != null ? ex.getMessage() : "Failed to read request payload");
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleIllegalState(IllegalStateException ex) {
        // Also thrown by infrastructure (file storage, Spring Batch launch), so keep the stack trace in logs
        // even though the client sees a 409 conflict.
        log.warn("Illegal state while handling request: {}", ex.getMessage(), ex);
        return problem(HttpStatus.CONFLICT, "Operation State Error", TYPE_CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String field = Objects.requireNonNullElse(ex.getName(), "parameter");
        return buildValidationProblemDetail(Map.of(field, "Invalid value: " + ex.getValue()));
    }

    @ExceptionHandler({ServletRequestBindingException.class, MissingServletRequestPartException.class})
    public ProblemDetail handleMissingRequestValue(Exception ex) {
        return buildBadRequest(ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableMessage() {
        return problem(HttpStatus.BAD_REQUEST, "JSON Parsing Error", TYPE_BAD_REQUEST,
                "Malformed request body or unknown properties");
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicate(DuplicateResourceException ex) {
        return problem(HttpStatus.CONFLICT, "Resource Conflict", TYPE_CONFLICT, ex.getMessage());
    }

    // Defensive only: no entity currently has a @Version field, so JPA optimistic locking never fires today;
    // the handler keeps the 409 contract ready if versioning is added later.
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock() {
        return problem(HttpStatus.CONFLICT, "Resource Conflict", TYPE_CONFLICT,
                "Resource was modified concurrently, please retry");
    }

    // 422: the request is well-formed but violates a business state rule (e.g. APPLIED -> OFFER).
    @ExceptionHandler(InvalidStateTransitionException.class)
    public ProblemDetail handleInvalidTransition(InvalidStateTransitionException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid State Transition", "invalid-state-transition",
                ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return buildBadRequest(ex.getMessage());
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ProblemDetail handlePropertyReference(PropertyReferenceException ex) {
        return buildBadRequest(ex.getMessage());
    }

    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ProblemDetail handleInvalidDataAccess(InvalidDataAccessApiUsageException ex) {
        return buildBadRequest(ex.getMostSpecificCause().getMessage());
    }

    @ExceptionHandler(SecurityException.class)
    public ProblemDetail handleSecurity(SecurityException ex) {
        return problem(HttpStatus.FORBIDDEN, "Access Denied", "forbidden", ex.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return problem(HttpStatus.CONFLICT, "Data Integrity Conflict", TYPE_CONFLICT,
                "Resource state or uniqueness constraint violated");
    }

    /**
     * Last-resort handler: security and framework exceptions that already carry an HTTP status are
     * re-thrown so the dedicated Spring Security / Spring MVC handlers produce the response.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) throws Exception {
        if (ex instanceof AuthenticationException
                || ex instanceof AccessDeniedException
                || ex instanceof ErrorResponse) {
            throw ex;
        }
        log.error("Unhandled exception in REST controller", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", "internal-error",
                "An unexpected internal error occurred");
    }

    private ProblemDetail buildValidationProblemDetail(Map<String, String> errors) {
        ProblemDetail problemDetail = problem(HttpStatus.BAD_REQUEST, "Validation Error", "validation",
                "Input validation failed");
        problemDetail.setProperty("errors", errors);
        return problemDetail;
    }

    private ProblemDetail buildBadRequest(String detail) {
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", TYPE_BAD_REQUEST, detail);
    }

    private static ProblemDetail problem(HttpStatus status, String title, String typeSlug, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setTitle(title);
        problemDetail.setType(URI.create(ERROR_TYPE_BASE_URI + typeSlug));
        problemDetail.setProperty(TIMESTAMP, Instant.now());
        return problemDetail;
    }
}
