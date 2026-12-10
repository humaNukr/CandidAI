package ua.edu.ukma.candidai.recruitment.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.recruitment.dto.request.ApplyForVacancyRequest;

public record ApplyForm(
        @NotBlank(message = "{application.candidateName.required}")
        @Size(max = 100, message = "{application.candidateName.size}")
        String candidateName,

        @NotBlank(message = "{application.email.required}")
        @Email(message = "{application.email.invalid}")
        @Size(max = 150, message = "{application.email.size}")
        String email,

        @Pattern(regexp = ApplyForVacancyRequest.PHONE_REGEX, message = "{application.phone.invalid}")
        String phone,

        MultipartFile resumeFile
) {
    public ApplyForm(String candidateName, String email, String phone) {
        this(candidateName, email, phone, null);
    }

    public static ApplyForm empty() {
        return new ApplyForm("", "", "", null);
    }
}
