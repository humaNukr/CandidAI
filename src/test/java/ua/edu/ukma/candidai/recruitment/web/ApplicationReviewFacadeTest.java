package ua.edu.ukma.candidai.recruitment.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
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

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;
import static ua.edu.ukma.candidai.recruitment.web.RecruitmentWebTestResources.*;

@ExtendWith(MockitoExtension.class)
class ApplicationReviewFacadeTest {

    @Mock
    private ApplicationService applicationService;

    @Mock
    private VacancyApi vacancyApi;

    @Mock
    private UserApi userApi;

    // Spy real MapStruct mapper so trimToNull and UI capability flags are verified alongside orchestration
    @Spy
    private ApplicationReviewMapper reviewMapper = Mappers.getMapper(ApplicationReviewMapper.class);

    @Mock
    private MessageSource messageSource;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ApplicationScreeningLookup screeningLookup;

    private ApplicationReviewFacade reviewFacade;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        reviewFacade = new ApplicationReviewFacade(
                applicationService,
                vacancyApi,
                userApi,
                reviewMapper,
                messageSource,
                fileStorageService,
                Optional.of(screeningLookup)
        );
    }

    @Test
    @DisplayName("loadReviewView should aggregate application, vacancy, screening, candidate, evaluation, and forms")
    void givenInterviewApplication_loadReviewView_shouldAssembleReviewView() {
        ApplicationResponse app = anApplicationResponse(ApplicationStatus.INTERVIEW, 88, "Strong Java skills");
        VacancyDetails vacancy = aVacancyDetails();
        ScreeningReportView screeningReport = new ScreeningReportView(
                DEFAULT_APPLICATION_ID,
                "COMPLETED",
                88,
                true,
                "Strong Java skills",
                List.of("Java 25"),
                List.of("Limited K8s"),
                List.of("Describe Spring Modulith boundaries"),
                null,
                DEFAULT_NOW
        );
        List<InterviewFeedbackResponse> feedbacks = List.of(aFeedbackResponse());
        EvaluationResult evaluation = anEvaluationResult();
        UserNotificationProfile candidateProfile = aCandidateProfile();
        UserNotificationProfile reviewerProfile = aReviewerProfile();
        ApplicationReviewView expected = anApplicationReviewView(
                app,
                vacancy,
                screeningReport,
                feedbacks,
                evaluation,
                candidateProfile,
                List.of(ApplicationStatus.OFFER, ApplicationStatus.REJECTED),
                ApplicationStatus.OFFER,
                REVIEWER_NAME
        );

        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(DEFAULT_VACANCY_ID)).thenReturn(vacancy);
        when(screeningLookup.findLatestScreening(DEFAULT_APPLICATION_ID)).thenReturn(Optional.of(screeningReport));
        when(applicationService.getFeedbacks(DEFAULT_APPLICATION_ID)).thenReturn(feedbacks);
        when(applicationService.evaluateCandidate(DEFAULT_APPLICATION_ID)).thenReturn(evaluation);
        when(userApi.getUserNotificationProfile(DEFAULT_CANDIDATE_ID)).thenReturn(Optional.of(candidateProfile));
        when(userApi.getUserNotificationProfileByEmail(REVIEWER_EMAIL)).thenReturn(Optional.of(reviewerProfile));

        ApplicationReviewView actual = reviewFacade.loadReviewView(DEFAULT_APPLICATION_ID, REVIEWER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("loadReviewView should use fallback defaults when vacancy is null and reviewer email is absent")
    void givenNullVacancyAndNoReviewer_loadReviewView_shouldUseFallbackDefaults() {
        ApplicationResponse app = anApplicationResponse(ApplicationStatus.SCREENING, 75, "Pending");
        EvaluationResult evaluation = anEvaluationResult();
        ApplicationReviewView expected = anApplicationReviewView(
                app,
                null,
                null,
                List.of(),
                evaluation,
                null,
                List.of(ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED),
                ApplicationStatus.INTERVIEW,
                ""
        );

        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(DEFAULT_VACANCY_ID)).thenReturn(null);
        when(screeningLookup.findLatestScreening(DEFAULT_APPLICATION_ID)).thenReturn(Optional.empty());
        when(applicationService.getFeedbacks(DEFAULT_APPLICATION_ID)).thenReturn(List.of());
        when(applicationService.evaluateCandidate(DEFAULT_APPLICATION_ID)).thenReturn(evaluation);
        when(userApi.getUserNotificationProfile(DEFAULT_CANDIDATE_ID)).thenReturn(Optional.empty());

        ApplicationReviewView actual = reviewFacade.loadReviewView(DEFAULT_APPLICATION_ID, null);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("loadResume should load stored file from FileStorageService with resolved media type")
    void givenApplicationWithStoredResume_loadResume_shouldReturnResourceAndMediaType() {
        ApplicationResponse app = anApplicationResponse(ApplicationStatus.SCREENING, 80, "Good");
        ByteArrayResource resource = new ByteArrayResource("pdf-bytes".getBytes());
        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(app);
        when(fileStorageService.loadFileAsResource("john_doe.pdf")).thenReturn(resource);

        ApplicationReviewFacade.ResumeDownload actual = reviewFacade.loadResume(DEFAULT_APPLICATION_ID);

        assertThat(actual.resource()).isSameAs(resource);
        assertThat(actual.mediaType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(actual.fileName()).isEqualTo("john_doe.pdf");
    }

    @Test
    @DisplayName("loadResume should throw ResourceNotFoundException when resumeUrl is missing")
    void givenMissingResumeUrl_loadResume_shouldThrowResourceNotFound() {
        ApplicationResponse app = new ApplicationResponse(
                DEFAULT_APPLICATION_ID, DEFAULT_VACANCY_ID, DEFAULT_CANDIDATE_ID, DEFAULT_CANDIDATE_NAME,
                DEFAULT_EMAIL, DEFAULT_PHONE, null, ApplicationStatus.APPLIED, null, null, DEFAULT_NOW, DEFAULT_NOW
        );
        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(app);

        assertThatThrownBy(() -> reviewFacade.loadResume(DEFAULT_APPLICATION_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("updateStatus should trim comment and delegate to ApplicationService")
    void givenStatusForm_updateStatus_shouldTrimCommentAndDelegate() {
        UpdateApplicationStatusForm form = aStatusForm(ApplicationStatus.SCREENING, "  Moving to screening  ");

        reviewFacade.updateStatus(DEFAULT_APPLICATION_ID, form);

        verify(applicationService).updateStatus(
                DEFAULT_APPLICATION_ID,
                anUpdateStatusRequest(ApplicationStatus.SCREENING, "Moving to screening")
        );
    }

    @Test
    @DisplayName("submitFeedback should resolve interviewerId and pass trimmed request to ApplicationService")
    void givenFeedbackFormAndReviewerEmail_submitFeedback_shouldResolveInterviewerIdAndDelegate() {
        SubmitInterviewFeedbackForm form = aFeedbackForm();
        UserNotificationProfile reviewerProfile = aReviewerProfile();

        when(userApi.getUserNotificationProfileByEmail(REVIEWER_EMAIL)).thenReturn(Optional.of(reviewerProfile));

        reviewFacade.submitFeedback(DEFAULT_APPLICATION_ID, form, REVIEWER_EMAIL);

        verify(applicationService).submitFeedback(
                DEFAULT_APPLICATION_ID,
                aSubmittedFeedbackRequest(),
                DEFAULT_FEEDBACK_ID
        );
    }

    @Test
    @DisplayName("resolveMessage should delegate localization lookup to MessageSource")
    void givenMessageCodeAndLocale_resolveMessage_shouldReturnLocalizedMessage() {
        when(messageSource.getMessage(
                "application.status.updated",
                null,
                "Application status updated successfully!",
                Locale.ENGLISH
        )).thenReturn("Application status updated successfully!");

        String actual = reviewFacade.resolveMessage(
                "application.status.updated",
                "Application status updated successfully!",
                Locale.ENGLISH
        );

        assertThat(actual).isEqualTo("Application status updated successfully!");
    }

    @Test
    @DisplayName("loadResume should resolve the DOCX media type for .docx resumes")
    void givenDocxResume_loadResume_shouldReturnDocxMediaType() {
        ApplicationResponse app = new ApplicationResponse(
                DEFAULT_APPLICATION_ID, DEFAULT_VACANCY_ID, DEFAULT_CANDIDATE_ID, DEFAULT_CANDIDATE_NAME,
                DEFAULT_EMAIL, DEFAULT_PHONE, "https://storage.candidai.ukma.edu.ua/resumes/cv.docx",
                ApplicationStatus.APPLIED, null, null, DEFAULT_NOW, DEFAULT_NOW
        );
        ByteArrayResource resource = new ByteArrayResource("docx-bytes".getBytes());
        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(app);
        when(fileStorageService.loadFileAsResource("cv.docx")).thenReturn(resource);

        ApplicationReviewFacade.ResumeDownload actual = reviewFacade.loadResume(DEFAULT_APPLICATION_ID);

        assertThat(actual.mediaType().toString())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(actual.fileName()).isEqualTo("cv.docx");
    }
}
