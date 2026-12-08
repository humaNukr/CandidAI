package ua.edu.ukma.candidai.recruitment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.validation.HasStatusUpdate;
import ua.edu.ukma.candidai.recruitment.validation.ValidStatusUpdate;

@Schema(description = "Request payload for updating application status")
@ValidStatusUpdate
public record UpdateApplicationStatusRequest(
        @Schema(description = "Target application status", example = "INTERVIEW")
        @NotNull(message = "Status is required")
        ApplicationStatus status,

        @Schema(description = "Recruiter note or comment", example = "Candidate demonstrated strong backend skills")
        @Size(max = 1000, message = "Comment must not exceed 1000 characters")
        String comment,

        @Schema(description = "Calculated matching score (0-100)", example = "88")
        @Min(value = 0, message = "Matching score must be between 0 and 100")
        @Max(value = 100, message = "Matching score must be between 0 and 100")
        Integer matchingScore
) implements HasStatusUpdate {
    public static UpdateApplicationStatusRequest of(ApplicationStatus status, String comment) {
        return new UpdateApplicationStatusRequest(status, comment, null);
    }
}
