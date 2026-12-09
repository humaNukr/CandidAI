package ua.edu.ukma.candidai.interview.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import ua.edu.ukma.candidai.interview.dto.InterviewSearchQuery;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class InterviewSearchQueryValidatorTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void givenSingleFilter_validate_shouldPass() {
        InterviewSearchQuery query = new InterviewSearchQuery(UUID.randomUUID(), null, null);

        Set<ConstraintViolation<InterviewSearchQuery>> violations = validator.validate(query);

        assertThat(violations).isEmpty();
    }

    @Test
    void givenNoFilters_validate_shouldFailOnFilterNode() {
        InterviewSearchQuery query = new InterviewSearchQuery(null, null, null);

        Set<ConstraintViolation<InterviewSearchQuery>> violations = validator.validate(query);

        assertThat(violations).hasSize(1);
        ConstraintViolation<InterviewSearchQuery> violation = violations.iterator().next();
        assertThat(violation.getPropertyPath().toString()).isEqualTo("filter");
        assertThat(violation.getMessage()).startsWith("At least one filter parameter must be provided");
    }

    @Test
    void givenMultipleFilters_validate_shouldFailOnFilterNode() {
        InterviewSearchQuery query = new InterviewSearchQuery(UUID.randomUUID(), null, InterviewStatus.SCHEDULED);

        Set<ConstraintViolation<InterviewSearchQuery>> violations = validator.validate(query);

        assertThat(violations).hasSize(1);
        ConstraintViolation<InterviewSearchQuery> violation = violations.iterator().next();
        assertThat(violation.getPropertyPath().toString()).isEqualTo("filter");
        assertThat(violation.getMessage()).startsWith("Only one filter parameter can be specified");
    }
}
