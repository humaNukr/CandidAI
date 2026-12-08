package ua.edu.ukma.candidai.common.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.UUID;

@Slf4j
// Runs after GlobalExceptionHandler (HIGHEST_PRECEDENCE) so only MVC HTML controllers reach this advice.
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@ControllerAdvice
public class WebExceptionAdvice {

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleNotFound(ResourceNotFoundException ex, Model model) {
        log.warn("Web resource not found: {}", ex.getMessage());
        model.addAttribute("errorMessage", ex.getMessage());
        return "error/404";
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
        model.addAttribute("errorMessage", "Invalid identifier: " + ex.getValue());
        return "error/404";
    }
}


