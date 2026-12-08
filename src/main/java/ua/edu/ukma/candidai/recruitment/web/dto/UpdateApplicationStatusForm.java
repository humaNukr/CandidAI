package ua.edu.ukma.candidai.recruitment.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.request.UpdateApplicationStatusRequest;
import ua.edu.ukma.candidai.recruitment.validation.HasStatusUpdate;
import ua.edu.ukma.candidai.recruitment.validation.ValidStatusUpdate;

@ValidStatusUpdate(message = "{application.status.commentRequired}")
public record UpdateApplicationStatusForm(
        @NotNull
        ApplicationStatus status,

        @Size(max = 1000)
        String comment
) implements HasStatusUpdate {

    public static UpdateApplicationStatusForm forStatus(ApplicationStatus status) {
        return new UpdateApplicationStatusForm(status, "");
    }

    public UpdateApplicationStatusRequest toRequest() {
        String normalizedComment = comment != null && !comment.isBlank() ? comment.trim() : null;
        return new UpdateApplicationStatusRequest(status, normalizedComment, null);
    }
}
