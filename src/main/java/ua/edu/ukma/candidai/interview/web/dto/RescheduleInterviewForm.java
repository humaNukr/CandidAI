package ua.edu.ukma.candidai.interview.web.dto;

import jakarta.validation.constraints.Future;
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
        Integer durationMinutes,

        @Size(max = 500)
        String meetingLink,

        @Size(max = 500)
        String reason
) {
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
