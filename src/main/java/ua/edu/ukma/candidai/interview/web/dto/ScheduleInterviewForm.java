package ua.edu.ukma.candidai.interview.web.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import ua.edu.ukma.candidai.interview.model.InterviewType;

import java.time.LocalDateTime;
import java.util.UUID;

public record ScheduleInterviewForm(
        @NotNull
        UUID applicationId,

        @NotBlank(message = "{interview.validation.interviewerRequired}")
        @Size(max = 120)
        String interviewerName,

        @NotNull(message = "{interview.validation.typeRequired}")
        InterviewType type,

        @NotNull(message = "{interview.validation.scheduledAtFuture}")
        @Future(message = "{interview.validation.scheduledAtFuture}")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime scheduledAt,

        @Positive(message = "{interview.validation.durationPositive}")
        @Max(480)
        Integer durationMinutes,

        @Size(max = 500)
        String meetingLink,

        @Size(max = 2000)
        String notes
) {
    private static final int DEFAULT_DURATION_MINUTES = 60;

    public static ScheduleInterviewForm emptyForApplication(UUID applicationId, String interviewerName) {
        return new ScheduleInterviewForm(
                applicationId,
                interviewerName != null ? interviewerName : "",
                InterviewType.TECHNICAL,
                null,
                DEFAULT_DURATION_MINUTES,
                "",
                ""
        );
    }
}
