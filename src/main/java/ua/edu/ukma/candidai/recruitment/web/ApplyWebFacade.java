package ua.edu.ukma.candidai.recruitment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ua.edu.ukma.candidai.common.storage.FileStorageService;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.request.ApplyForVacancyRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.service.ApplicationService;
import ua.edu.ukma.candidai.recruitment.web.dto.ApplyForm;
import ua.edu.ukma.candidai.user.UserApi;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Orchestrates the candidate "apply for vacancy" web flow so that {@link ApplicationWebController}
 * stays limited to HTTP routing, form validation and view selection.
 */
@Service
@RequiredArgsConstructor
public class ApplyWebFacade {

    private static final long MAX_RESUME_SIZE_BYTES = 10L * 1024 * 1024;
    private static final String STORAGE_URL_PREFIX = "https://storage.candidai.ukma.edu.ua/resumes/";

    private final ApplicationService applicationService;
    private final FileStorageService fileStorageService;
    private final UserApi userApi;
    private final VacancyApi vacancyApi;

    public String resolveVacancyTitle(UUID vacancyId) {
        VacancyDetails details = vacancyApi.getVacancyDetails(vacancyId);
        return details != null ? details.title() : "";
    }

    /**
     * Builds the apply page state: a pre-filled form and edit flags for an existing application.
     */
    public ApplyPageState loadApplyPage(UUID vacancyId, String candidateEmail) {
        Optional<UserNotificationProfile> profile = findProfile(candidateEmail);
        Optional<ApplicationResponse> existing = profile
                .flatMap(p -> applicationService.findCandidateApplication(vacancyId, p.userId()));

        // Reuse the apply form as edit mode if the candidate already applied to this vacancy
        if (existing.isPresent()) {
            ApplicationResponse application = existing.get();
            ApplyForm form = new ApplyForm(
                    application.candidateName(),
                    application.email(),
                    Objects.requireNonNullElse(application.phone(), ""),
                    Objects.requireNonNullElse(application.resumeUrl(), "")
            );
            return ApplyPageState.forExisting(form, application.status());
        }

        String candidateName = profile.map(UserNotificationProfile::fullName).orElse("");
        String email = Objects.requireNonNullElse(candidateEmail, "");
        return ApplyPageState.forNew(new ApplyForm(Objects.requireNonNullElse(candidateName, ""), email, "", ""));
    }

    /**
     * Resolves only the edit flags (used when re-rendering a form that failed validation).
     */
    public ApplyPageState loadEditState(UUID vacancyId, String candidateEmail) {
        return findProfile(candidateEmail)
                .flatMap(p -> applicationService.findCandidateApplication(vacancyId, p.userId()))
                .map(existing -> ApplyPageState.forExisting(null, existing.status()))
                .orElseGet(() -> ApplyPageState.forNew(null));
    }

    /**
     * Creates a new application or updates the candidate's existing one while it is still editable.
     */
    public ApplySubmission submit(UUID vacancyId, String candidateEmail, ApplyForm form) {
        Optional<UUID> candidateId = findProfile(candidateEmail).map(UserNotificationProfile::userId);
        if (candidateId.isEmpty()) {
            return new ApplySubmission(ApplySubmission.Outcome.CANDIDATE_NOT_FOUND, null);
        }

        ApplyForVacancyRequest request = toRequest(vacancyId, candidateId.get(), form, resolveResumeUrl(form));
        Optional<ApplicationResponse> existing = applicationService.findCandidateApplication(
                vacancyId, candidateId.get()
        );

        if (existing.isEmpty()) {
            applicationService.apply(request);
            return new ApplySubmission(ApplySubmission.Outcome.CREATED, ApplicationStatus.APPLIED);
        }

        ApplicationStatus currentStatus = existing.get().status();
        // Reject edits once screening has started even if the form POST was submitted directly
        if (!currentStatus.isCandidateEditable()) {
            return new ApplySubmission(ApplySubmission.Outcome.LOCKED, currentStatus);
        }

        applicationService.updateApplication(vacancyId, candidateId.get(), request);
        return new ApplySubmission(ApplySubmission.Outcome.UPDATED, currentStatus);
    }

    private Optional<UserNotificationProfile> findProfile(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return userApi.getUserNotificationProfileByEmail(email);
    }

    private String resolveResumeUrl(ApplyForm form) {
        if (form.resumeFile() != null && !form.resumeFile().isEmpty()) {
            if (form.resumeFile().getSize() > MAX_RESUME_SIZE_BYTES) {
                throw new IllegalArgumentException("Resume file size must not exceed 10 MB");
            }
            String name = form.resumeFile().getOriginalFilename();
            String lower = name != null ? name.toLowerCase(java.util.Locale.ROOT) : "";
            if (!lower.endsWith(".pdf") && !lower.endsWith(".docx")) {
                throw new IllegalArgumentException("Only PDF and DOCX resume files are supported");
            }
            String storedFileName = fileStorageService.storeFile(form.resumeFile());
            // Full URL satisfies @URL on forms/DTOs; DefaultResumeContentExtractor reads the last segment.
            return STORAGE_URL_PREFIX + storedFileName;
        }
        return form.resumeUrl();
    }

    private static ApplyForVacancyRequest toRequest(
            UUID vacancyId, UUID candidateId, ApplyForm form, String resumeUrl) {
        String phone = form.phone() != null && !form.phone().isBlank() ? form.phone() : null;
        return new ApplyForVacancyRequest(
                vacancyId,
                candidateId,
                form.candidateName(),
                form.email(),
                phone,
                resumeUrl
        );
    }

    public record ApplyPageState(ApplyForm form, boolean edit, boolean canEdit, String applicationStatus) {

        static ApplyPageState forNew(ApplyForm form) {
            return new ApplyPageState(form, false, true, null);
        }

        static ApplyPageState forExisting(ApplyForm form, ApplicationStatus status) {
            return new ApplyPageState(form, true, status.isCandidateEditable(), status.name());
        }
    }

    public record ApplySubmission(Outcome outcome, ApplicationStatus status) {

        public enum Outcome {
            CREATED,
            UPDATED,
            LOCKED,
            CANDIDATE_NOT_FOUND
        }
    }
}
