package ua.edu.ukma.candidai.recruitment.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateApplicationStatusRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 50, 100})
    @DisplayName("matchingScore within 0..100 should be accepted")
    void givenScoreInRange_validate_shouldHaveNoViolations(int score) {
        UpdateApplicationStatusRequest request = new UpdateApplicationStatusRequest(
                ApplicationStatus.SCREENING, "ok", score
        );

        assertThat(validator.validate(request)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101, 1000})
    @DisplayName("matchingScore outside 0..100 should be rejected")
    void givenScoreOutOfRange_validate_shouldReportMatchingScoreViolation(int score) {
        UpdateApplicationStatusRequest request = new UpdateApplicationStatusRequest(
                ApplicationStatus.SCREENING, "ok", score
        );

        Set<ConstraintViolation<UpdateApplicationStatusRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("matchingScore");
    }
}
