package ua.edu.ukma.candidai.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.multipart.MultipartException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Renders friendly Thymeleaf error pages for browser (non-REST) controllers.
 * REST controllers are handled earlier by {@link GlobalExceptionHandler}.
 * This advice has no selector, so it technically applies to every controller; @Order makes the REST-only
 * advice win for @RestController beans. Exceptions not listed here (e.g. unexpected RuntimeExceptions) are
 * left to Spring Boot's /error mechanism, which renders the templates/error pages without exposing details.
 * Some web controllers catch business exceptions themselves to redirect back with a flash message instead.
 */
@Slf4j
// Runs after GlobalExceptionHandler (HIGHEST_PRECEDENCE) so only MVC HTML controllers reach this advice.
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@ControllerAdvice
public class WebExceptionAdvice {

    private static final String NOT_FOUND_VIEW = "error/404";
    private static final String CLIENT_ERROR_VIEW = "error/4xx";
    private static final String ERROR_MESSAGE = "errorMessage";
    private static final String STATUS = "status";

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleNotFound(ResourceNotFoundException ex, Model model) {
        log.warn("Web resource not found: {}", ex.getMessage());
        model.addAttribute(ERROR_MESSAGE, ex.getMessage());
        return NOT_FOUND_VIEW;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HandlerMethod handlerMethod,
            Model model) throws MethodArgumentTypeMismatchException {
        // Let REST controllers and non-UUID type mismatches fall through to default 400 ProblemDetail handling.
        if (AnnotatedElementUtils.hasAnnotation(handlerMethod.getBeanType(), RestController.class)
                || !UUID.class.equals(ex.getRequiredType())) {
            throw ex;
        }
        log.warn("Invalid path or query parameter '{}': {}", ex.getName(), ex.getMessage());
        model.addAttribute(ERROR_MESSAGE, "Invalid identifier: " + ex.getValue());
        return NOT_FOUND_VIEW;
    }

    // OptimisticLockingFailureException is defensive: no entity declares @Version at the moment.
    @ExceptionHandler({
            DuplicateResourceException.class,
            DataIntegrityViolationException.class,
            OptimisticLockingFailureException.class
    })
    public String handleConflict(RuntimeException ex, Model model, HttpServletResponse response) {
        return clientError(HttpStatus.CONFLICT, ex, model, response);
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public String handleInvalidTransition(
            InvalidStateTransitionException ex, Model model, HttpServletResponse response) {
        return clientError(HttpStatus.UNPROCESSABLE_CONTENT, ex, model, response);
    }

    /**
     * Multipart parsing fails before the REST handler is resolved, so {@link GlobalExceptionHandler}
     * (scoped to {@code @RestController}) never sees these exceptions. For {@code /api/**} we therefore
     * write an RFC 9457 problem document ourselves instead of rendering an HTML error page.
     */
    @ExceptionHandler(MultipartException.class)
    public String handleMultipart(
            MultipartException ex, HttpServletRequest request, Model model, HttpServletResponse response)
            throws IOException {
        HttpStatus status = ex instanceof MaxUploadSizeExceededException
                ? HttpStatus.CONTENT_TOO_LARGE : HttpStatus.BAD_REQUEST;
        if (request.getRequestURI().startsWith("/api/")) {
            log.warn("API multipart request rejected with {}: {}", status.value(), ex.getMessage());
            writeApiProblem(request, response, status, status == HttpStatus.CONTENT_TOO_LARGE
                    ? "Payload Too Large" : "Bad Request",
                    status == HttpStatus.CONTENT_TOO_LARGE
                            ? "Uploaded file exceeds the maximum allowed size"
                            : "Malformed multipart request");
            return null;
        }
        return clientError(status, ex, model, response);
    }

    /** Unknown URLs never reach a controller, so render the friendly 404 page (or problem+json for /api). */
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleNoResource(
            NoResourceFoundException ex, HttpServletRequest request, Model model, HttpServletResponse response)
            throws IOException {
        log.warn("No resource found for {}", request.getRequestURI());
        if (request.getRequestURI().startsWith("/api/")) {
            writeApiProblem(request, response, HttpStatus.NOT_FOUND, "Resource Not Found", "Resource not found");
            return null;
        }
        model.addAttribute(ERROR_MESSAGE, "Page not found");
        return NOT_FOUND_VIEW;
    }

    private static void writeApiProblem(
            HttpServletRequest request, HttpServletResponse response, HttpStatus status, String title, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String slug = switch (status) {
            case CONTENT_TOO_LARGE -> "payload-too-large";
            case NOT_FOUND -> "not-found";
            default -> "bad-request";
        };
        String body = "{\"type\":\"https://candidai.ukma.edu.ua/errors/" + slug + "\","
                + "\"title\":\"" + title + "\",\"status\":" + status.value() + ","
                + "\"detail\":\"" + detail + "\",\"instance\":\""
                + request.getRequestURI().replace("\\", "\\\\").replace("\"", "\\\"") + "\","
                + "\"timestamp\":\"" + Instant.now() + "\"}";
        response.getWriter().write(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public String handleBadRequest(IllegalArgumentException ex, Model model, HttpServletResponse response) {
        return clientError(HttpStatus.BAD_REQUEST, ex, model, response);
    }

    private static String clientError(
            HttpStatus status, RuntimeException ex, Model model, HttpServletResponse response) {
        log.warn("Web request rejected with {}: {}", status.value(), ex.getMessage());
        response.setStatus(status.value());
        model.addAttribute(STATUS, status.value());
        return CLIENT_ERROR_VIEW;
    }
}

