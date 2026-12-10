package ua.edu.ukma.candidai.user.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record NotificationEmailForm(
        @Email(message = "{profile.notificationEmail.invalid}")
        @Size(max = 150, message = "{profile.notificationEmail.size}")
        String notificationEmail
) {

    public NotificationEmailForm {
        // Normalize blank input to null so clearing the field reverts delivery back to the login email.
        notificationEmail = notificationEmail != null && !notificationEmail.isBlank()
                ? notificationEmail.trim()
                : null;
    }
}
