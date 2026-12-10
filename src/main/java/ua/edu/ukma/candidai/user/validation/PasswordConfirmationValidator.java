package ua.edu.ukma.candidai.user.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import ua.edu.ukma.candidai.common.util.ValidationUtils;
import ua.edu.ukma.candidai.user.web.dto.RegisterForm;

public class PasswordConfirmationValidator implements ConstraintValidator<ValidPasswordConfirmation, RegisterForm> {

    @Override
    public boolean isValid(RegisterForm form, ConstraintValidatorContext context) {
        if (form == null || form.password() == null || form.confirmPassword() == null) {
            return true;
        }
        if (!form.password().equals(form.confirmPassword())) {
            // Attach mismatch to confirmPassword so Thymeleaf highlights the confirmation input.
            ValidationUtils.addViolation(
                    context.getDefaultConstraintMessageTemplate(),
                    "confirmPassword",
                    context
            );
            return false;
        }
        return true;
    }
}
