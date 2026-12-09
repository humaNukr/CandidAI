package ua.edu.ukma.candidai.interview.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import ua.edu.ukma.candidai.common.util.ValidationUtils;
import ua.edu.ukma.candidai.interview.dto.InterviewSearchQuery;

import java.util.Objects;
import java.util.stream.Stream;

/**
 * Class-level (cross-field) constraint for {@link InterviewSearchQuery}: a single-field annotation cannot see
 * the other query parameters. Violations are reported under the synthetic "filter" key in the 400 response.
 */
public class InterviewSearchQueryValidator implements ConstraintValidator<ValidInterviewSearch, InterviewSearchQuery> {

    @Override
    public boolean isValid(InterviewSearchQuery query, ConstraintValidatorContext context) {
        if (query == null) {
            return true;
        }
        // Require exactly one filter so REST callers cannot trigger an unbounded scan or ambiguous query.
        long filterCount = Stream.of(query.applicationId(), query.interviewerId(), query.status())
                .filter(Objects::nonNull)
                .count();
        if (filterCount == 0) {
            ValidationUtils.addViolation(
                    "At least one filter parameter must be provided: applicationId, interviewerId, or status",
                    "filter",
                    context
            );
            return false;
        }
        if (filterCount > 1) {
            ValidationUtils.addViolation(
                    "Only one filter parameter can be specified at a time: applicationId, interviewerId, or status",
                    "filter",
                    context
            );
            return false;
        }
        return true;
    }
}
