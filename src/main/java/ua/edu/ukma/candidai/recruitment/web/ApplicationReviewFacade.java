package ua.edu.ukma.candidai.recruitment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import ua.edu.ukma.candidai.common.assessment.ApplicationScreeningLookup;
import ua.edu.ukma.candidai.common.assessment.ScreeningReportView;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.storage.FileStorageService;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;
import ua.edu.ukma.candidai.recruitment.service.ApplicationService;
import ua.edu.ukma.candidai.recruitment.service.strategy.EvaluationResult;
import ua.edu.ukma.candidai.recruitment.web.dto.SubmitInterviewFeedbackForm;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;
import ua.edu.ukma.candidai.user.UserApi;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ApplicationReviewFacade {

    private static final MediaType DOCX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private final ApplicationService applicationService;
    private final VacancyApi vacancyApi;
    private final UserApi userApi;
    private final ApplicationReviewMapper reviewMapper;
    private final MessageSource messageSource;
    private final FileStorageService fileStorageService;
    // Optional lookup preserves Modulith boundaries and keeps unit tests decoupled from assessment.
    private final Optional<ApplicationScreeningLookup> screeningLookup;

    public ApplicationReviewView loadReviewView(UUID applicationId, String reviewerEmail) {
        // Aggregate application, vacancy, evaluation, and user profiles from module APIs for the review page
        ApplicationResponse application = applicationService.getById(applicationId);
        VacancyDetails vacancy = vacancyApi.getVacancyDetails(application.vacancyId());
        ScreeningReportView screeningReport = resolveScreeningReport(applicationId);
        List<InterviewFeedbackResponse> feedbacks = applicationService.getFeedbacks(applicationId);
        EvaluationResult evaluation = applicationService.evaluateCandidate(applicationId);

        UserNotificationProfile candidateProfile = resolveCandidateProfile(application.candidateId());
        List<ApplicationStatus> availableStatuses = resolveAvailableStatuses(application.status());
        UpdateApplicationStatusForm defaultStatusForm = buildDefaultStatusForm(
                application.status(),
                availableStatuses
        );
        SubmitInterviewFeedbackForm defaultFeedbackForm = buildDefaultFeedbackForm(reviewerEmail);

        return reviewMapper.toReviewView(
                application,
                vacancy,
                screeningReport,
                feedbacks,
                evaluation,
                candidateProfile,
                availableStatuses,
                defaultStatusForm,
                defaultFeedbackForm
        );
    }

    public ResumeDownload loadResume(UUID applicationId) {
        ApplicationResponse application = applicationService.getById(applicationId);
        String resumeUrl = application.resumeUrl();
        if (resumeUrl == null || resumeUrl.isBlank()) {
            throw new ResourceNotFoundException("Resume not found for application: " + applicationId);
        }
        String storedFileName = extractStoredFileName(resumeUrl);
        Resource resource = fileStorageService.loadFileAsResource(storedFileName);
        MediaType mediaType = storedFileName.toLowerCase(Locale.ROOT).endsWith(".docx")
                ? DOCX_MEDIA_TYPE
                : MediaType.APPLICATION_PDF;
        String displayFileName = ApplyWebFacade.extractDisplayFileName(storedFileName);
        return new ResumeDownload(resource, mediaType, displayFileName != null ? displayFileName : storedFileName);
    }

    public void updateStatus(UUID applicationId, UpdateApplicationStatusForm form) {
        applicationService.updateStatus(applicationId, form.toRequest());
    }

    public void submitFeedback(UUID applicationId, SubmitInterviewFeedbackForm form, String reviewerEmail) {
        // Resolve authenticated reviewer's userId when available; falls back to null for unlinked accounts
        UUID interviewerId = resolveInterviewerProfile(reviewerEmail)
                .map(UserNotificationProfile::userId)
                .orElse(null);

        applicationService.submitFeedback(applicationId, reviewMapper.toFeedbackRequest(form), interviewerId);
    }

    public String resolveMessage(String code, String defaultMessage, Locale locale) {
        return messageSource.getMessage(code, null, defaultMessage, locale);
    }

    private ScreeningReportView resolveScreeningReport(UUID applicationId) {
        if (screeningLookup == null) {
            return null;
        }
        return screeningLookup.flatMap(lookup -> lookup.findLatestScreening(applicationId)).orElse(null);
    }

    private static String extractStoredFileName(String resumeUrl) {
        String sanitized = resumeUrl.trim();
        int queryIdx = sanitized.indexOf('?');
        if (queryIdx >= 0) {
            sanitized = sanitized.substring(0, queryIdx);
        }
        int lastSlash = sanitized.lastIndexOf('/');
        return lastSlash >= 0 ? sanitized.substring(lastSlash + 1) : sanitized;
    }

    private List<ApplicationStatus> resolveAvailableStatuses(ApplicationStatus currentStatus) {
        return Arrays.stream(ApplicationStatus.values())
                .filter(currentStatus::canTransitionTo)
                .toList();
    }

    private UserNotificationProfile resolveCandidateProfile(UUID candidateId) {
        if (candidateId == null) {
            return null;
        }
        return userApi.getUserNotificationProfile(candidateId).orElse(null);
    }

    private Optional<UserNotificationProfile> resolveInterviewerProfile(String reviewerEmail) {
        String normalizedEmail = reviewMapper.trimToNull(reviewerEmail);
        if (normalizedEmail == null) {
            return Optional.empty();
        }
        return userApi.getUserNotificationProfileByEmail(normalizedEmail);
    }

    private String resolveInterviewerName(String reviewerEmail) {
        String normalizedEmail = reviewMapper.trimToNull(reviewerEmail);
        if (normalizedEmail == null) {
            return "";
        }
        return resolveInterviewerProfile(normalizedEmail)
                .map(UserNotificationProfile::fullName)
                .orElse(normalizedEmail);
    }

    private UpdateApplicationStatusForm buildDefaultStatusForm(
            ApplicationStatus currentStatus,
            List<ApplicationStatus> availableStatuses) {
        // Fall back to currentStatus in terminal states (HIRED/REJECTED) so Thymeleaf select binding stays non-null
        ApplicationStatus defaultTarget = availableStatuses.isEmpty()
                ? currentStatus
                : availableStatuses.getFirst();
        return UpdateApplicationStatusForm.forStatus(defaultTarget);
    }

    private SubmitInterviewFeedbackForm buildDefaultFeedbackForm(String reviewerEmail) {
        return SubmitInterviewFeedbackForm.withInterviewer(resolveInterviewerName(reviewerEmail));
    }

    public record ResumeDownload(Resource resource, MediaType mediaType, String fileName) {
    }
}
