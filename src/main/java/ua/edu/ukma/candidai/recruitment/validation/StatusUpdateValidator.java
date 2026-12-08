package ua.edu.ukma.candidai.recruitment.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import ua.edu.ukma.candidai.common.util.ValidationUtils;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

public class StatusUpdateValidator implements ConstraintValidator<ValidStatusUpdate, HasStatusUpdate> {

    @Override
    public boolean isValid(HasStatusUpdate request, ConstraintValidatorContext context) {
        if (request == null || request.status() == null) {
            return true;
        }

        if (request.status() == ApplicationStatus.REJECTED
                && (request.comment() == null || request.comment().trim().isEmpty())) {
            ValidationUtils.addViolation(
                    context.getDefaultConstraintMessageTemplate(),
                    "comment",
                    context
            );
            return false;
        }

        return true;
    }
}
