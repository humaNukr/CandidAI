package ua.edu.ukma.candidai.assessment.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates AI structured-output payloads against Jakarta Bean Validation constraints.
 */
public final class PayloadValidator {

    private static final Validator VALIDATOR = buildValidator();

    private PayloadValidator() {
    }

    public static <T> void validateOrThrow(T payload) {
        Set<ConstraintViolation<T>> violations = VALIDATOR.validate(payload);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new IllegalStateException(message);
        }
    }

    private static Validator buildValidator() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            return factory.getValidator();
        }
    }
}
