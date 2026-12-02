package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = ImageFileValidator.class)
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidImageFile {

    long DEFAULT_MAX_SIZE_BYTES = 10L * 1024 * 1024;

    String message() default "{assessment.validation.file.invalid}";

    long maxSizeBytes() default DEFAULT_MAX_SIZE_BYTES;

    String[] allowedTypes() default {"image/png", "image/jpeg", "image/webp"};

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
