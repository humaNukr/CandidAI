package ua.edu.ukma.candidai.recruitment.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.storage.FileStorageService;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.request.ApplyForVacancyRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.service.ApplicationService;
import ua.edu.ukma.candidai.recruitment.web.ApplyWebFacade.ApplySubmission;
import ua.edu.ukma.candidai.recruitment.web.ApplyWebFacade.CandidateApplicationView;
import ua.edu.ukma.candidai.recruitment.web.dto.ApplyForm;
import ua.edu.ukma.candidai.user.UserApi;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplyWebFacadeTest {

    private static final UUID VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final UUID CANDIDATE_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID APPLICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String EMAIL = "candidate@candidai.com";
    private static final String UUID_PREFIX = "c4d6d34f-4bf3-4902-8d39-cbeb00735c1c_";

    @Mock
    private ApplicationService applicationService;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private UserApi userApi;

    @Mock
    private VacancyApi vacancyApi;

    @InjectMocks
    private ApplyWebFacade facade;

    private static ApplicationResponse application(String resumeUrl, ApplicationStatus status) {
        return new ApplicationResponse(
                APPLICATION_ID, VACANCY_ID, CANDIDATE_ID, "Jane Doe", EMAIL, "+380501234567",
                resumeUrl, status, null, null, Instant.now(), Instant.now()
        );
    }

    private void givenCandidate() {
        when(userApi.getUserNotificationProfileByEmail(EMAIL)).thenReturn(
                Optional.of(new UserNotificationProfile(CANDIDATE_ID, "Jane Doe", EMAIL, null)));
    }

    @Test
    @DisplayName("resolveResumeHref - should route locally stored resumes through the web resume endpoint")
    void givenLocalResume_resolveResumeHref_shouldPointToWebEndpoint() {
        ApplicationResponse app = application(ApplyWebFacade.STORAGE_URL_PREFIX + UUID_PREFIX + "cv.pdf",
                ApplicationStatus.APPLIED);

        assertThat(ApplyWebFacade.resolveResumeHref(app)).isEqualTo("/applications/" + APPLICATION_ID + "/resume");
    }

    @Test
    @DisplayName("resolveResumeHref - should keep external URLs and return null for missing resumes")
    void givenExternalOrMissingResume_resolveResumeHref_shouldKeepUrlOrReturnNull() {
        assertThat(ApplyWebFacade.resolveResumeHref(
                application("https://example.com/cv.pdf", ApplicationStatus.APPLIED)))
                .isEqualTo("https://example.com/cv.pdf");
        assertThat(ApplyWebFacade.resolveResumeHref(application(" ", ApplicationStatus.APPLIED))).isNull();
        assertThat(ApplyWebFacade.resolveResumeHref(application(null, ApplicationStatus.APPLIED))).isNull();
        assertThat(ApplyWebFacade.resolveResumeHref(null)).isNull();
    }

    @Test
    @DisplayName("isLocalStoredResume - should recognise storage prefix, API download path and bare file names")
    void givenVariousUrls_isLocalStoredResume_shouldClassifyCorrectly() {
        assertThat(ApplyWebFacade.isLocalStoredResume(null)).isFalse();
        assertThat(ApplyWebFacade.isLocalStoredResume("  ")).isFalse();
        assertThat(ApplyWebFacade.isLocalStoredResume("/api/v1/resumes/download/cv.pdf")).isTrue();
        assertThat(ApplyWebFacade.isLocalStoredResume("cv.pdf")).isTrue();
        assertThat(ApplyWebFacade.isLocalStoredResume("http://example.com/cv.pdf")).isFalse();
    }

    @Test
    @DisplayName("extractDisplayFileName - should strip query string and uuid storage prefix")
    void givenStoredFileName_extractDisplayFileName_shouldStripPrefix() {
        assertThat(ApplyWebFacade.extractDisplayFileName(null)).isNull();
        assertThat(ApplyWebFacade.extractDisplayFileName(" ")).isNull();
        assertThat(ApplyWebFacade.extractDisplayFileName(
                ApplyWebFacade.STORAGE_URL_PREFIX + UUID_PREFIX + "resume.pdf?token=1")).isEqualTo("resume.pdf");
        assertThat(ApplyWebFacade.extractDisplayFileName("resume.pdf")).isEqualTo("resume.pdf");
    }

    @Test
    @DisplayName("hasUploadedFile / isSupportedResumeExtension - should validate uploaded file presence and type")
    void givenFiles_fileHelpers_shouldValidatePresenceAndExtension() {
        MockMultipartFile pdf = new MockMultipartFile("resumeFile", "CV.PDF", "application/pdf", new byte[]{1});
        MockMultipartFile txt = new MockMultipartFile("resumeFile", "cv.txt", "text/plain", new byte[]{1});
        MockMultipartFile empty = new MockMultipartFile("resumeFile", "cv.pdf", "application/pdf", new byte[0]);

        assertThat(ApplyWebFacade.hasUploadedFile(null)).isFalse();
        assertThat(ApplyWebFacade.hasUploadedFile(empty)).isFalse();
        assertThat(ApplyWebFacade.hasUploadedFile(pdf)).isTrue();
        assertThat(ApplyWebFacade.isSupportedResumeExtension(pdf)).isTrue();
        assertThat(ApplyWebFacade.isSupportedResumeExtension(txt)).isFalse();
    }

    @Test
    @DisplayName("resolveResumeHrefs - should map only applications that have a resume")
    void givenApplications_resolveResumeHrefs_shouldSkipMissingResumes() {
        ApplicationResponse withResume = application("https://example.com/cv.pdf", ApplicationStatus.APPLIED);

        Map<UUID, String> hrefs = facade.resolveResumeHrefs(
                List.of(withResume, application(null, ApplicationStatus.APPLIED)));

        assertThat(hrefs).containsOnlyKeys(APPLICATION_ID).containsValue("https://example.com/cv.pdf");
    }

    @Test
    @DisplayName("submit - should store a new resume file when editing an existing APPLIED application")
    void givenExistingApplicationAndNewFile_submit_shouldStoreFileAndUpdate() {
        givenCandidate();
        when(applicationService.findCandidateApplication(VACANCY_ID, CANDIDATE_ID))
                .thenReturn(Optional.of(application("old.pdf", ApplicationStatus.APPLIED)));
        when(fileStorageService.storeFile(any())).thenReturn("stored_cv.pdf");
        MockMultipartFile pdf = new MockMultipartFile("resumeFile", "cv.pdf", "application/pdf", new byte[]{1, 2});

        ApplySubmission submission = facade.submit(VACANCY_ID, EMAIL,
                new ApplyForm("Jane Doe", EMAIL, "+380501234567", pdf));

        assertThat(submission.outcome()).isEqualTo(ApplySubmission.Outcome.UPDATED);
        verify(applicationService).updateApplication(VACANCY_ID, CANDIDATE_ID, new ApplyForVacancyRequest(
                VACANCY_ID, CANDIDATE_ID, "Jane Doe", EMAIL, "+380501234567",
                ApplyWebFacade.STORAGE_URL_PREFIX + "stored_cv.pdf"));
    }

    @Test
    @DisplayName("submit - should reject files over 10 MB before touching storage")
    void givenOversizedFile_submit_shouldThrowAndSkipStorage() {
        givenCandidate();
        when(applicationService.findCandidateApplication(VACANCY_ID, CANDIDATE_ID)).thenReturn(Optional.empty());
        MockMultipartFile big = new MockMultipartFile("resumeFile", "cv.pdf", "application/pdf",
                new byte[(int) ApplyWebFacade.MAX_RESUME_SIZE_BYTES + 1]);

        assertThatThrownBy(() -> facade.submit(VACANCY_ID, EMAIL, new ApplyForm("Jane", EMAIL, "", big)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10 MB");
        verify(fileStorageService, never()).storeFile(any());
    }

    @Test
    @DisplayName("submit - should reject unsupported file extensions before touching storage")
    void givenUnsupportedExtension_submit_shouldThrowAndSkipStorage() {
        givenCandidate();
        when(applicationService.findCandidateApplication(VACANCY_ID, CANDIDATE_ID)).thenReturn(Optional.empty());
        MockMultipartFile txt = new MockMultipartFile("resumeFile", "cv.txt", "text/plain", new byte[]{1});

        assertThatThrownBy(() -> facade.submit(VACANCY_ID, EMAIL, new ApplyForm("Jane", EMAIL, "", txt)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PDF and DOCX");
        verify(fileStorageService, never()).storeFile(any());
    }

    @Test
    @DisplayName("loadMyApplications - should sort newest first and gracefully handle deleted vacancies")
    void givenCandidateApplications_loadMyApplications_shouldSortDescAndHandleDeletedVacancy() {
        givenCandidate();
        UUID archivedVacancyId = UUID.fromString("00000000-0000-0000-0000-000000000099");
        Instant olderTime = Instant.parse("2026-10-01T10:00:00Z");
        Instant newerTime = Instant.parse("2026-10-02T10:00:00Z");
        ApplicationResponse olderApp = new ApplicationResponse(
                UUID.randomUUID(), archivedVacancyId, CANDIDATE_ID, "Jane Doe", EMAIL, "+380501234567",
                ApplyWebFacade.STORAGE_URL_PREFIX + UUID_PREFIX + "old_cv.pdf",
                ApplicationStatus.REJECTED, 55, "Not a match", olderTime, olderTime
        );
        ApplicationResponse newerApp = new ApplicationResponse(
                APPLICATION_ID, VACANCY_ID, CANDIDATE_ID, "Jane Doe", EMAIL, "+380501234567",
                ApplyWebFacade.STORAGE_URL_PREFIX + UUID_PREFIX + "new_cv.pdf",
                ApplicationStatus.APPLIED, null, null, newerTime, newerTime
        );
        when(applicationService.getApplicationsByCandidate(CANDIDATE_ID)).thenReturn(List.of(olderApp, newerApp));
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(
                new VacancyDetails(VACANCY_ID, "Senior Java Engineer", "Desc", List.of("Java"), List.of(), "Senior")
        );
        when(vacancyApi.isVacancyOpen(VACANCY_ID)).thenReturn(true);
        when(vacancyApi.getVacancyDetails(archivedVacancyId)).thenThrow(new ResourceNotFoundException("Deleted"));

        List<CandidateApplicationView> result = facade.loadMyApplications(EMAIL);

        assertThat(result).containsExactly(
                new CandidateApplicationView(
                        APPLICATION_ID, VACANCY_ID, "Senior Java Engineer", true,
                        ApplicationStatus.APPLIED, true, null, null, "new_cv.pdf", newerTime
                ),
                new CandidateApplicationView(
                        olderApp.id(), archivedVacancyId, "", false,
                        ApplicationStatus.REJECTED, false, 55, "Not a match", "old_cv.pdf", olderTime
                )
        );
    }

    @Test
    @DisplayName("loadMyApplications - should return empty list when candidate profile is not found")
    void givenMissingCandidate_loadMyApplications_shouldReturnEmptyList() {
        when(userApi.getUserNotificationProfileByEmail(EMAIL)).thenReturn(Optional.empty());

        List<CandidateApplicationView> result = facade.loadMyApplications(EMAIL);

        assertThat(result).isEmpty();
        verify(applicationService, never()).getApplicationsByCandidate(any());
    }
}
