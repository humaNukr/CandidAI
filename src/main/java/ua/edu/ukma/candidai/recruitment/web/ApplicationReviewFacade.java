package ua.edu.ukma.candidai.recruitment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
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

    private final ApplicationService applicationService;
    private final VacancyApi vacancyApi;
    private final UserApi userApi;
    private final ApplicationReviewMapper reviewMapper;
    private final MessageSource messageSource;

    public ApplicationReviewView loadReviewView(UUID applicationId, String reviewerEmail) {
        // Aggregate application, vacancy, evaluation, and user profiles from module APIs for the review page
        ApplicationResponse application = applicationService.getById(applicationId);
        VacancyDetails vacancy = vacancyApi.getVacancyDetails(application.vacancyId());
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
                feedbacks,
                evaluation,
                candidateProfile,
                availableStatuses,
                defaultStatusForm,
                defaultFeedbackForm
        );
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
}
