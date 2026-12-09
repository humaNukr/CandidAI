package ua.edu.ukma.candidai.interview.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = InterviewSearchQueryValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidInterviewSearch {

    String message() default "Exactly one filter parameter must be provided: applicationId, interviewerId, or status";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
