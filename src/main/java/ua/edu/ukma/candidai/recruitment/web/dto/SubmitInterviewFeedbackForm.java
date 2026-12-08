package ua.edu.ukma.candidai.recruitment.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ua.edu.ukma.candidai.recruitment.dto.model.InterviewDecision;

public record SubmitInterviewFeedbackForm(
        @NotBlank(message = "{application.feedback.interviewerRequired}")
        @Size(max = 100)
        String interviewerName,

        @NotNull(message = "{application.feedback.scoreRange}")
        @Min(value = 1, message = "{application.feedback.scoreRange}")
        @Max(value = 5, message = "{application.feedback.scoreRange}")
        Integer technicalScore,

        @NotBlank(message = "{application.feedback.notesRequired}")
        @Size(max = 2000)
        String notes,

        @NotNull(message = "{application.feedback.decisionRequired}")
        InterviewDecision decision
) {
    public static SubmitInterviewFeedbackForm withInterviewer(String interviewerName) {
        return new SubmitInterviewFeedbackForm(
                interviewerName != null ? interviewerName : "",
                4,
                "",
                InterviewDecision.HIRE
        );
    }
}
