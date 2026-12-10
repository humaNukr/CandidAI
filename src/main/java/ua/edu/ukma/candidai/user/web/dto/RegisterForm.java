package ua.edu.ukma.candidai.user.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ua.edu.ukma.candidai.user.validation.ValidPasswordConfirmation;

@ValidPasswordConfirmation
public record RegisterForm(
        @NotBlank(message = "{register.form.fullName.required}")
        @Size(min = 2, max = 120, message = "{register.form.fullName.size}")
        String fullName,

        @NotBlank(message = "{register.form.email.required}")
        @Email(message = "{register.form.email.invalid}")
        @Size(max = 120, message = "{register.form.email.size}")
        String email,

        @NotBlank(message = "{register.form.password.required}")
        @Size(min = 8, max = 100, message = "{register.form.password.size}")
        String password,

        @NotBlank(message = "{register.form.confirmPassword.required}")
        String confirmPassword
) {

    public static RegisterForm empty() {
        return new RegisterForm("", "", "", "");
    }
}
