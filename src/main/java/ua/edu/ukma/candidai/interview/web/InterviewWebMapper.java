package ua.edu.ukma.candidai.interview.web;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import ua.edu.ukma.candidai.common.config.GlobalMapperConfig;
import ua.edu.ukma.candidai.interview.dto.CancelInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.dto.RescheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.ScheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.web.dto.CancelInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.InterviewListItemView;
import ua.edu.ukma.candidai.interview.web.dto.RescheduleInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.ScheduleInterviewForm;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;

import java.time.Instant;
import java.util.UUID;

// MapStruct generates the implementation at compile time; "expression" mappings call the default methods below.
@Mapper(config = GlobalMapperConfig.class)
interface InterviewWebMapper {

    @Mapping(target = "interview", source = "interview")
    @Mapping(target = "candidateName", expression = "java(resolveCandidateName(interview, details))")
    @Mapping(target = "candidateEmail", expression = "java(resolveCandidateEmail(details))")
    @Mapping(target = "canModify", expression = "java(isModifiable(interview))")
    InterviewListItemView toListItemView(InterviewResponse interview, ApplicationDetails details);

    @Mapping(target = "applicationId", source = "form.applicationId")
    @Mapping(target = "interviewerId", source = "interviewerId")
    @Mapping(target = "interviewerName", expression = "java(trim(form.interviewerName()))")
    @Mapping(target = "type", source = "form.type")
    @Mapping(target = "scheduledAt", source = "scheduledAt")
    @Mapping(target = "durationMinutes", source = "form.durationMinutes")
    @Mapping(target = "meetingLink", expression = "java(trimToNull(form.meetingLink()))")
    @Mapping(target = "notes", expression = "java(trimToNull(form.notes()))")
    ScheduleInterviewRequest toScheduleRequest(
            ScheduleInterviewForm form,
            UUID interviewerId,
            Instant scheduledAt
    );

    @Mapping(target = "newScheduledAt", source = "newScheduledAt")
    @Mapping(target = "durationMinutes", source = "form.durationMinutes")
    @Mapping(target = "meetingLink", expression = "java(trimToNull(form.meetingLink()))")
    @Mapping(target = "reason", expression = "java(trimToNull(form.reason()))")
    RescheduleInterviewRequest toRescheduleRequest(RescheduleInterviewForm form, Instant newScheduledAt);

    @Mapping(target = "reason", expression = "java(trim(form.reason()))")
    CancelInterviewRequest toCancelRequest(CancelInterviewForm form);

    // Falls back to the application id when the application could not be loaded (details == null).
    default String resolveCandidateName(InterviewResponse interview, ApplicationDetails details) {
        if (details != null) {
            return details.candidateName();
        }
        return interview != null && interview.applicationId() != null ? interview.applicationId().toString() : "";
    }

    default String resolveCandidateEmail(ApplicationDetails details) {
        return details != null && details.email() != null ? details.email() : "";
    }

    // UI-only hint that hides action buttons for COMPLETED/CANCELLED; the entity still enforces the rule.
    default boolean isModifiable(InterviewResponse interview) {
        return interview != null && interview.status() != null && !interview.status().isTerminal();
    }

    default String trim(String value) {
        return value != null ? value.trim() : null;
    }

    default String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
