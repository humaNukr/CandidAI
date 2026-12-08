package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AiPayloadValidator {

    private final Validator validator;

    public <T> T validateOrThrow(T payload) {
        // Throw IllegalStateException so callers can distinguish invalid AI output from IO errors.
        if (payload == null) {
            throw new IllegalStateException("Empty response received from AI model.");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            // Sort property paths for deterministic error messages in logs, tests, and audit records.
            String details = violations.stream()
                    .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .collect(Collectors.joining("; "));
            throw new IllegalStateException("AI response failed validation: " + details);
        }
        return payload;
    }
}
