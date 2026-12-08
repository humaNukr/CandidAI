package ua.edu.ukma.candidai.interview.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelInterviewForm(
        @NotBlank(message = "{interview.validation.reasonRequired}")
        @Size(max = 500)
        String reason
) {
    public static CancelInterviewForm empty() {
        return new CancelInterviewForm("");
    }
}
