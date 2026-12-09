package ua.edu.ukma.candidai.interview.web;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.dto.RescheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.ScheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.service.InterviewService;
import ua.edu.ukma.candidai.interview.web.dto.CancelInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.InterviewListItemView;
import ua.edu.ukma.candidai.interview.web.dto.RescheduleInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.ScheduleInterviewForm;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.user.UserApi;
import ua.edu.ukma.candidai.user.UserNotificationProfile;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewWebFacade {

    // HTML datetime-local inputs omit timezone offsets, so UI times map to Europe/Kyiv
    private static final ZoneId KYIV_ZONE = ZoneId.of("Europe/Kyiv");

    private final InterviewService interviewService;
    private final RecruitmentApi recruitmentApi;
    private final UserApi userApi;
    private final MessageSource messageSource;
    private final InterviewWebMapper interviewWebMapper;

    public List<InterviewListItemView> getInterviews(
            InterviewStatus status,
            boolean mine,
            UUID applicationId,
            String currentUserEmail) {
        List<InterviewResponse> interviews = resolveInterviews(status, mine, applicationId, currentUserEmail);

        return toListItemViews(interviews);
    }

    public List<InterviewResponse> getMyInterviews(String candidateEmail) {
        return resolveUserProfile(candidateEmail)
                .map(profile -> interviewService.getInterviewsForCandidate(profile.userId()))
                .orElse(List.of());
    }

    public ApplicationDetails getApplicationContext(UUID applicationId) {
        return recruitmentApi.getApplication(applicationId);
    }

    public ApplicationDetails findApplicationContext(UUID applicationId) {
        return findApplicationOrNull(applicationId);
    }

    public ScheduleInterviewForm buildScheduleForm(UUID applicationId, String currentUserEmail) {
        String defaultInterviewer = resolveUserProfile(currentUserEmail)
                .map(UserNotificationProfile::fullName)
                .orElse("");

        return ScheduleInterviewForm.emptyForApplication(applicationId, defaultInterviewer);
    }

    public InterviewResponse schedule(ScheduleInterviewForm form, String currentUserEmail) {
        // The logged-in staff member becomes the interviewer (receives the notifications); the name is free text.
        UUID interviewerId = resolveUserProfile(currentUserEmail)
                .map(UserNotificationProfile::userId)
                .orElse(null);

        ScheduleInterviewRequest request = interviewWebMapper.toScheduleRequest(
                form,
                interviewerId,
                toKyivInstant(form.scheduledAt())
        );

        return interviewService.scheduleInterview(request);
    }

    public InterviewResponse getInterview(UUID interviewId) {
        return interviewService.getInterviewById(interviewId);
    }

    public RescheduleInterviewForm buildRescheduleForm(InterviewResponse interview) {
        return RescheduleInterviewForm.from(interview, KYIV_ZONE);
    }

    public InterviewResponse reschedule(UUID interviewId, RescheduleInterviewForm form) {
        RescheduleInterviewRequest request = interviewWebMapper.toRescheduleRequest(
                form,
                toKyivInstant(form.newScheduledAt())
        );

        return interviewService.rescheduleInterview(interviewId, request);
    }

    public InterviewResponse cancel(UUID interviewId, CancelInterviewForm form) {
        return interviewService.cancelInterview(interviewId, interviewWebMapper.toCancelRequest(form));
    }

    public InterviewResponse complete(UUID interviewId) {
        return interviewService.completeInterview(interviewId);
    }

    public String resolveMessage(String code, String defaultMessage, Locale locale) {
        return messageSource.getMessage(code, null, defaultMessage, locale);
    }

    private List<InterviewResponse> resolveInterviews(
            InterviewStatus status,
            boolean mine,
            UUID applicationId,
            String currentUserEmail) {
        UUID interviewerId = null;
        if (mine) {
            Optional<UserNotificationProfile> profile = resolveUserProfile(currentUserEmail);
            if (profile.isEmpty()) {
                return List.of();
            }
            interviewerId = profile.get().userId();
        }

        // Fetch the narrowest indexed slice first, then apply remaining filters in memory
        List<InterviewResponse> base = fetchBaseInterviews(status, interviewerId, applicationId);
        return applyFiltersAndSort(base, status, interviewerId);
    }

    private List<InterviewResponse> fetchBaseInterviews(
            InterviewStatus status,
            UUID interviewerId,
            UUID applicationId) {
        if (applicationId != null) {
            return interviewService.getInterviewsByApplicationId(applicationId);
        }

        if (interviewerId != null) {
            return interviewService.getInterviewsByInterviewerId(interviewerId);
        }

        if (status != null) {
            return interviewService.getInterviewsByStatus(status);
        }

        return interviewService.getAllInterviews();
    }

    private List<InterviewResponse> applyFiltersAndSort(
            List<InterviewResponse> interviews,
            InterviewStatus status,
            UUID interviewerId) {
        return interviews.stream()
                .filter(interview -> status == null || interview.status() == status)
                .filter(interview -> interviewerId == null || interviewerId.equals(interview.interviewerId()))
                .sorted(Comparator.comparing(
                        InterviewResponse::scheduledAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    private List<InterviewListItemView> toListItemViews(List<InterviewResponse> interviews) {
        // Cache per-request application lookups when an application has multiple interview rounds
        Map<UUID, ApplicationDetails> appCache = new HashMap<>();

        return interviews.stream()
                .map(interview -> toListItemView(interview, appCache))
                .toList();
    }

    private InterviewListItemView toListItemView(
            InterviewResponse interview,
            Map<UUID, ApplicationDetails> appCache) {
        ApplicationDetails details = appCache.computeIfAbsent(interview.applicationId(), this::findApplicationOrNull);

        return interviewWebMapper.toListItemView(interview, details);
    }

    private ApplicationDetails findApplicationOrNull(UUID applicationId) {
        if (applicationId == null) {
            return null;
        }

        // Degrade gracefully so a missing application record never breaks the whole interview list
        try {
            return recruitmentApi.getApplication(applicationId);
        } catch (ResourceNotFoundException ex) {
            log.debug("Application {} not found while enriching interview view", applicationId);
            return null;
        }
    }

    private Optional<UserNotificationProfile> resolveUserProfile(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }

        return userApi.getUserNotificationProfileByEmail(email);
    }

    private Instant toKyivInstant(LocalDateTime dateTime) {
        return dateTime.atZone(KYIV_ZONE).toInstant();
    }
}
