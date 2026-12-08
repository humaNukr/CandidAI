package ua.edu.ukma.candidai.recruitment.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.request.UpdateApplicationStatusRequest;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;

import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;

class StatusUpdateValidatorTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    @DisplayName("REJECTED request with blank comment should fail validation on comment")
    void givenRejectedRequestWithoutComment_validate_shouldFailOnComment() {
        UpdateApplicationStatusRequest request = anUpdateStatusRequest(ApplicationStatus.REJECTED, "   ");

        Set<ConstraintViolation<UpdateApplicationStatusRequest>> violations = validator.validate(request);

        assertThat(violations)
                .hasSize(1)
                .allSatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo("comment");
                    assertThat(violation.getMessage()).isEqualTo("Comment is required when status is REJECTED");
                });
    }

    @Test
    @DisplayName("REJECTED form with blank comment should fail validation on comment")
    void givenRejectedFormWithoutComment_validate_shouldFailOnComment() {
        UpdateApplicationStatusForm form = new UpdateApplicationStatusForm(ApplicationStatus.REJECTED, "  ");

        Set<ConstraintViolation<UpdateApplicationStatusForm>> violations = validator.validate(form);

        assertThat(violations)
                .hasSize(1)
                .allSatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo("comment");
                    assertThat(violation.getMessage()).isEqualTo("{application.status.commentRequired}");
                });
    }

    @Test
    @DisplayName("REJECTED form with valid comment should pass validation")
    void givenRejectedFormWithComment_validate_shouldPass() {
        UpdateApplicationStatusForm form = new UpdateApplicationStatusForm(
                ApplicationStatus.REJECTED,
                "Insufficient Spring Boot experience"
        );

        Set<ConstraintViolation<UpdateApplicationStatusForm>> violations = validator.validate(form);

        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("Non-REJECTED form without comment should pass validation")
    void givenScreeningFormWithoutComment_validate_shouldPass() {
        UpdateApplicationStatusForm form = UpdateApplicationStatusForm.forStatus(ApplicationStatus.SCREENING);

        Set<ConstraintViolation<UpdateApplicationStatusForm>> violations = validator.validate(form);

        assertThat(violations).isEmpty();
    }
}
