package ua.edu.ukma.candidai.interview.web.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;

import java.time.LocalDateTime;
import java.time.ZoneId;

public record RescheduleInterviewForm(
        @NotNull(message = "{interview.validation.scheduledAtFuture}")
        @Future(message = "{interview.validation.scheduledAtFuture}")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        LocalDateTime newScheduledAt,

        @Positive(message = "{interview.validation.durationPositive}")
        @Max(value = MAX_DURATION_MINUTES, message = "{interview.validation.durationMax}")
        Integer durationMinutes,

        @Size(max = 500)
        String meetingLink,

        @Size(max = 500)
        String reason
) {
    private static final int MAX_DURATION_MINUTES = 480;

    public static RescheduleInterviewForm from(InterviewResponse interview, ZoneId zoneId) {
        LocalDateTime localScheduledAt = interview.scheduledAt() != null
                ? LocalDateTime.ofInstant(interview.scheduledAt(), zoneId).withSecond(0).withNano(0)
                : null;
        return new RescheduleInterviewForm(
                localScheduledAt,
                interview.durationMinutes(),
                interview.meetingLink(),
                ""
        );
    }
}
