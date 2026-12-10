package ua.edu.ukma.candidai.recruitment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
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

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Orchestrates the candidate "apply for vacancy" web flow so that {@link ApplicationWebController}
 * stays limited to HTTP routing, form validation and view selection.
 */
@Service
@RequiredArgsConstructor
public class ApplyWebFacade {

    public static final long MAX_RESUME_SIZE_BYTES = 10L * 1024 * 1024;
    public static final String STORAGE_URL_PREFIX = "https://storage.candidai.ukma.edu.ua/resumes/";
    private static final String API_DOWNLOAD_PREFIX = "/api/v1/resumes/download/";
    private static final int UUID_PREFIX_SEPARATOR_INDEX = 36;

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
                    Objects.requireNonNullElse(application.phone(), "")
            );
            return ApplyPageState.forExisting(
                    form,
                    application.status(),
                    extractDisplayFileName(application.resumeUrl())
            );
        }

        String candidateName = profile.map(UserNotificationProfile::fullName).orElse("");
        String email = Objects.requireNonNullElse(candidateEmail, "");
        return ApplyPageState.forNew(new ApplyForm(Objects.requireNonNullElse(candidateName, ""), email, ""));
    }

    /**
     * Resolves only the edit flags (used when re-rendering a form that failed validation).
     */
    public ApplyPageState loadEditState(UUID vacancyId, String candidateEmail) {
        return findProfile(candidateEmail)
                .flatMap(p -> applicationService.findCandidateApplication(vacancyId, p.userId()))
                .map(existing -> ApplyPageState.forExisting(
                        null,
                        existing.status(),
                        extractDisplayFileName(existing.resumeUrl())
                ))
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

        Optional<ApplicationResponse> existing = applicationService.findCandidateApplication(
                vacancyId, candidateId.get()
        );

        if (existing.isEmpty()) {
            String resumeUrl = storeResume(form.resumeFile());
            applicationService.apply(toRequest(vacancyId, candidateId.get(), form, resumeUrl));
            return new ApplySubmission(ApplySubmission.Outcome.CREATED, ApplicationStatus.APPLIED);
        }

        ApplicationStatus currentStatus = existing.get().status();
        // Reject edits once screening has started even if the form POST was submitted directly
        if (!currentStatus.isCandidateEditable()) {
            return new ApplySubmission(ApplySubmission.Outcome.LOCKED, currentStatus);
        }

        // Preserve previously uploaded resume when candidate edits only contact details without uploading a new file.
        String resumeUrl = hasUploadedFile(form.resumeFile())
                ? storeResume(form.resumeFile())
                : existing.get().resumeUrl();
        applicationService.updateApplication(
                vacancyId,
                candidateId.get(),
                toRequest(vacancyId, candidateId.get(), form, resumeUrl)
        );
        return new ApplySubmission(ApplySubmission.Outcome.UPDATED, currentStatus);
    }

    /**
     * Loads the candidate's applications sorted newest-first with resolved vacancy titles.
     */
    public List<CandidateApplicationView> loadMyApplications(String candidateEmail) {
        Optional<UserNotificationProfile> profile = findProfile(candidateEmail);
        if (profile.isEmpty()) {
            return List.of();
        }

        List<ApplicationResponse> applications = applicationService.getApplicationsByCandidate(profile.get().userId());
        Map<UUID, VacancySummary> vacancyCache = new HashMap<>();
        return applications.stream()
                .sorted(Comparator.comparing(
                        ApplicationResponse::appliedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .map(app -> toCandidateView(app, resolveVacancySummary(app.vacancyId(), vacancyCache)))
                .toList();
    }

    public Map<UUID, String> resolveResumeHrefs(java.util.List<ApplicationResponse> applications) {
        return applications.stream()
                .filter(app -> app.resumeUrl() != null && !app.resumeUrl().isBlank())
                .collect(Collectors.toMap(
                        ApplicationResponse::id,
                        ApplyWebFacade::resolveResumeHref
                ));
    }

    public static String resolveResumeHref(ApplicationResponse app) {
        if (app == null || app.resumeUrl() == null || app.resumeUrl().isBlank()) {
            return null;
        }
        // Route locally stored resumes through the session-authenticated web endpoint instead of the fake domain.
        if (isLocalStoredResume(app.resumeUrl())) {
            return "/applications/" + app.id() + "/resume";
        }
        return app.resumeUrl();
    }

    public static boolean isLocalStoredResume(String resumeUrl) {
        if (resumeUrl == null || resumeUrl.isBlank()) {
            return false;
        }
        String trimmed = resumeUrl.trim();
        return trimmed.startsWith(STORAGE_URL_PREFIX)
                || trimmed.startsWith(API_DOWNLOAD_PREFIX)
                || (!trimmed.startsWith("http://") && !trimmed.startsWith("https://"));
    }

    public static String extractDisplayFileName(String resumeUrl) {
        if (resumeUrl == null || resumeUrl.isBlank()) {
            return null;
        }
        String segment = resumeUrl.trim();
        int queryIdx = segment.indexOf('?');
        if (queryIdx >= 0) {
            segment = segment.substring(0, queryIdx);
        }
        int lastSlash = segment.lastIndexOf('/');
        String fileName = lastSlash >= 0 ? segment.substring(lastSlash + 1) : segment;
        // Strip the "<uuid>_" storage prefix when displaying to the candidate.
        if (fileName.length() > UUID_PREFIX_SEPARATOR_INDEX + 1
                && fileName.charAt(UUID_PREFIX_SEPARATOR_INDEX) == '_') {
            return fileName.substring(UUID_PREFIX_SEPARATOR_INDEX + 1);
        }
        return fileName;
    }

    public static boolean hasUploadedFile(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    public static boolean isSupportedResumeExtension(MultipartFile file) {
        String name = file.getOriginalFilename();
        String lower = name != null ? name.toLowerCase(Locale.ROOT) : "";
        return lower.endsWith(".pdf") || lower.endsWith(".docx");
    }

    private Optional<UserNotificationProfile> findProfile(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return userApi.getUserNotificationProfileByEmail(email);
    }

    private String storeResume(MultipartFile file) {
        if (!hasUploadedFile(file)) {
            throw new IllegalArgumentException("Resume file is required");
        }
        if (file.getSize() > MAX_RESUME_SIZE_BYTES) {
            throw new IllegalArgumentException("Resume file size must not exceed 10 MB");
        }
        if (!isSupportedResumeExtension(file)) {
            throw new IllegalArgumentException("Only PDF and DOCX resume files are supported");
        }
        String storedFileName = fileStorageService.storeFile(file);
        // Full URL satisfies @URL on ApplyForVacancyRequest; web UI serves it via /applications/{id}/resume.
        return STORAGE_URL_PREFIX + storedFileName;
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

    private VacancySummary resolveVacancySummary(UUID vacancyId, Map<UUID, VacancySummary> cache) {
        return cache.computeIfAbsent(vacancyId, id -> {
            try {
                VacancyDetails details = vacancyApi.getVacancyDetails(id);
                String title = details != null && details.title() != null ? details.title() : "";
                boolean open = vacancyApi.isVacancyOpen(id);
                return new VacancySummary(title, open);
            } catch (ResourceNotFoundException ex) {
                return new VacancySummary("", false);
            }
        });
    }

    private static CandidateApplicationView toCandidateView(ApplicationResponse app, VacancySummary vacancy) {
        return new CandidateApplicationView(
                app.id(),
                app.vacancyId(),
                vacancy.title(),
                vacancy.open(),
                app.status(),
                app.status() != null && app.status().isCandidateEditable(),
                app.matchingScore(),
                app.comment(),
                extractDisplayFileName(app.resumeUrl()),
                app.appliedAt()
        );
    }

    private record VacancySummary(String title, boolean open) {
    }

    public record CandidateApplicationView(
            UUID id,
            UUID vacancyId,
            String vacancyTitle,
            boolean vacancyOpen,
            ApplicationStatus status,
            boolean editable,
            Integer matchingScore,
            String comment,
            String resumeFileName,
            Instant appliedAt
    ) {
    }

    public record ApplyPageState(
            ApplyForm form,
            boolean edit,
            boolean canEdit,
            String applicationStatus,
            String existingResumeName
    ) {

        static ApplyPageState forNew(ApplyForm form) {
            return new ApplyPageState(form, false, true, null, null);
        }

        static ApplyPageState forExisting(ApplyForm form, ApplicationStatus status, String existingResumeName) {
            return new ApplyPageState(form, true, status.isCandidateEditable(), status.name(), existingResumeName);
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
