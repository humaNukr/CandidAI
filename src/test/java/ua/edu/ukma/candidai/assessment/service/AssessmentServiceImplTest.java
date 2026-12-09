package ua.edu.ukma.candidai.assessment.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentServiceImplTest {

    private static final UUID RECORD_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");
    private static final UUID APP_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final Instant NOW = Instant.parse("2026-09-21T10:00:00Z");
    private static final int PASS_SCORE = 85;
    private static final int FAIL_SCORE = 30;

    @Mock
    private AiScreeningService aiScreeningService;

    @Mock
    private AiAnalysisRecordRepository aiAnalysisRecordRepository;

    @Mock
    private ResumeContentExtractor resumeContentExtractor;

    @Mock
    private RecruitmentApi recruitmentApi;

    @Mock
    private VacancyApi vacancyApi;

    @Mock
    private CommonGenerator commonGenerator;

    @InjectMocks
    private AssessmentServiceImpl assessmentService;

    @Test
    @DisplayName("executeScreening - should persist JPA record and move status to SCREENING when candidate passes")
    void givenPassingScreening_executeScreening_shouldPersistRecordAndUpdateStatusToScreening() {
        ApplicationDetails app = sampleApplication();
        VacancyDetails vacancy = sampleVacancy();
        AiScreeningResult result = AiScreeningResult.completed(
                APP_ID, VACANCY_ID, PASS_SCORE, true, "Strong fit",
                List.of("Java"), List.of(), List.of("Q1"), NOW
        );

        when(recruitmentApi.getApplication(APP_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(vacancy);
        when(resumeContentExtractor.extractText(any(), any())).thenReturn("Java resume text");
        when(aiScreeningService.screenCandidate(eq(APP_ID), any(), eq(vacancy))).thenReturn(result);
        when(commonGenerator.uuid()).thenReturn(RECORD_ID);

        AiScreeningResult actual = assessmentService.executeScreening(APP_ID);

        assertThat(actual).isEqualTo(result);

        ArgumentCaptor<AiAnalysisRecord> captor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(aiAnalysisRecordRepository).save(captor.capture());
        AiAnalysisRecord saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(RECORD_ID);
        assertThat(saved.getApplicationId()).isEqualTo(APP_ID);
        assertThat(saved.getVacancyId()).isEqualTo(VACANCY_ID);
        assertThat(saved.getFileName()).isEqualTo("jane.pdf");
        assertThat(saved.getContentType()).isEqualTo("application/pdf");
        assertThat(saved.getStatus()).isEqualTo(AiAnalysisStatus.COMPLETED);
        assertThat(saved.getMatchingScore()).isEqualTo(PASS_SCORE);
        assertThat(saved.getPassed()).isTrue();
        assertThat(saved.getStrengths()).containsExactly("Java");
        assertThat(saved.getSuggestedQuestions()).containsExactly("Q1");
        assertThat(saved.getProcessingTimeMs()).isGreaterThanOrEqualTo(0L);

        verify(recruitmentApi).updateStatus(
                eq(APP_ID), eq(ApplicationStatus.SCREENING), eq(PASS_SCORE), contains("85")
        );
    }

    @Test
    @DisplayName("executeScreening - should persist JPA record and move status to REJECTED when candidate fails")
    void givenFailingScreening_executeScreening_shouldUpdateStatusToRejected() {
        ApplicationDetails app = new ApplicationDetails(
                APP_ID, VACANCY_ID, "Jane Doe", "test@example.com", "+380501112233",
                "https://storage.candidai.ukma.edu.ua/resumes/jane.docx?token=abc",
                ApplicationStatus.APPLIED, null
        );
        VacancyDetails vacancy = sampleVacancy();
        AiScreeningResult result = AiScreeningResult.completed(
                APP_ID, VACANCY_ID, FAIL_SCORE, false, "Lacks Java knowledge",
                List.of(), List.of("Java"), List.of(), NOW
        );

        when(recruitmentApi.getApplication(APP_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(vacancy);
        when(resumeContentExtractor.extractText(any(), any())).thenReturn("Non-technical resume");
        when(aiScreeningService.screenCandidate(eq(APP_ID), any(), eq(vacancy))).thenReturn(result);
        when(commonGenerator.uuid()).thenReturn(RECORD_ID);

        AiScreeningResult actual = assessmentService.executeScreening(APP_ID);

        assertThat(actual).isEqualTo(result);
        ArgumentCaptor<AiAnalysisRecord> captor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(aiAnalysisRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getFileName()).isEqualTo("jane.docx");
        assertThat(captor.getValue().getContentType())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

        verify(recruitmentApi).updateStatus(
                eq(APP_ID),
                eq(ApplicationStatus.REJECTED),
                eq(FAIL_SCORE),
                eq("Lacks Java knowledge")
        );
    }

    @Test
    @DisplayName("executeScreening - should persist FAILED record and not change status when AI screening fails")
    void givenFailedScreening_executeScreening_shouldNotUpdateStatus() {
        ApplicationDetails app = new ApplicationDetails(
                APP_ID, VACANCY_ID, "Jane Doe", "test@example.com", "+380501112233",
                null, ApplicationStatus.APPLIED, null
        );
        VacancyDetails vacancy = sampleVacancy();
        AiScreeningResult result = AiScreeningResult.failed(
                APP_ID, VACANCY_ID, "Gemini API unavailable", NOW
        );

        when(recruitmentApi.getApplication(APP_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(vacancy);
        when(resumeContentExtractor.extractText(any(), any())).thenReturn("Resume text");
        when(aiScreeningService.screenCandidate(eq(APP_ID), any(), eq(vacancy))).thenReturn(result);
        when(commonGenerator.uuid()).thenReturn(RECORD_ID);

        AiScreeningResult actual = assessmentService.executeScreening(APP_ID);

        assertThat(actual).isEqualTo(result);
        ArgumentCaptor<AiAnalysisRecord> captor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(aiAnalysisRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AiAnalysisStatus.FAILED);
        assertThat(captor.getValue().getFileName()).isEqualTo("resume.txt");
        assertThat(captor.getValue().getContentType()).isEqualTo("text/plain");
        assertThat(captor.getValue().getErrorMessage()).isEqualTo("Gemini API unavailable");

        verify(recruitmentApi, never()).updateStatus(any(), any(), any());
        verify(recruitmentApi, never()).updateStatus(any(), any(), any(), any());
    }

    @Test
    @DisplayName("executeScreening - should not update status if candidate is already in SCREENING status")
    void givenPassingScreeningWhenAlreadyScreening_executeScreening_shouldNotUpdateStatus() {
        ApplicationDetails app = new ApplicationDetails(
                APP_ID, VACANCY_ID, "Jane Doe", "test@example.com", "+380501112233",
                "https://storage.candidai.ukma.edu.ua/resumes/jane.pdf", ApplicationStatus.SCREENING, null
        );
        VacancyDetails vacancy = sampleVacancy();
        AiScreeningResult result = AiScreeningResult.completed(
                APP_ID, VACANCY_ID, PASS_SCORE, true, "Strong fit",
                List.of("Java"), List.of(), List.of("Q1"), NOW
        );

        when(recruitmentApi.getApplication(APP_ID)).thenReturn(app);
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(vacancy);
        when(resumeContentExtractor.extractText(any(), any())).thenReturn("Java resume text");
        when(aiScreeningService.screenCandidate(eq(APP_ID), any(), eq(vacancy))).thenReturn(result);
        when(commonGenerator.uuid()).thenReturn(RECORD_ID);

        AiScreeningResult actual = assessmentService.executeScreening(APP_ID);

        assertThat(actual).isEqualTo(result);
        verify(aiAnalysisRecordRepository).save(any(AiAnalysisRecord.class));
        verify(recruitmentApi, never()).updateStatus(any(), any(), any());
        verify(recruitmentApi, never()).updateStatus(any(), any(), any(), any());
    }

    @Test
    @DisplayName("executeScreening - should reject re-screening of an already HIRED application without calling AI")
    void givenHiredApplication_executeScreening_shouldThrowInvalidStateTransition() {
        ApplicationDetails app = new ApplicationDetails(
                APP_ID, VACANCY_ID, "Jane Doe", "test@example.com", "+380501112233",
                "https://storage.candidai.ukma.edu.ua/resumes/jane.pdf", ApplicationStatus.HIRED, null
        );
        when(recruitmentApi.getApplication(APP_ID)).thenReturn(app);

        assertThatThrownBy(() -> assessmentService.executeScreening(APP_ID))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(aiScreeningService, never()).screenCandidate(any(), any(), any());
        verify(aiAnalysisRecordRepository, never()).save(any(AiAnalysisRecord.class));
    }

    @Test
    @DisplayName("getScreeningResult - should return latest screening result mapped from JPA record")
    void givenExistingId_getScreeningResult_shouldReturnResult() {
        AiScreeningResult expected = AiScreeningResult.completed(
                APP_ID, VACANCY_ID, PASS_SCORE, true, "Strong fit",
                List.of("Java"), List.of(), List.of("Q1"), NOW
        );
        AiAnalysisRecord record = AiAnalysisRecord.fromScreeningResult(
                RECORD_ID, expected, "jane.pdf", "application/pdf", 120L
        );

        when(aiAnalysisRecordRepository.findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APP_ID,
                AiAnalysisRecord.RESUME_SCREENING_CATEGORY
        )).thenReturn(Optional.of(record));

        AiScreeningResult actual = assessmentService.getScreeningResult(APP_ID);

        assertThat(actual).isEqualTo(expected);
        verify(aiAnalysisRecordRepository).findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APP_ID,
                AiAnalysisRecord.RESUME_SCREENING_CATEGORY
        );
    }

    @Test
    @DisplayName("getScreeningResult - should throw ResourceNotFoundException when not found")
    void givenNonExistentId_getScreeningResult_shouldThrowException() {
        when(aiAnalysisRecordRepository.findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APP_ID,
                AiAnalysisRecord.RESUME_SCREENING_CATEGORY
        )).thenReturn(Optional.empty());

        assertThatThrownBy(() -> assessmentService.getScreeningResult(APP_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Screening result not found");

        verify(aiAnalysisRecordRepository).findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APP_ID,
                AiAnalysisRecord.RESUME_SCREENING_CATEGORY
        );
    }

    @Test
    @DisplayName("getAnalysisHistory - should return mapped page of analysis history records")
    void givenFilterAndPageable_getAnalysisHistory_shouldReturnMappedPage() {
        Pageable pageable = PageRequest.of(0, 10);
        AiAnalysisRecord record = AiAnalysisRecord.builder()
                .id(RECORD_ID)
                .fileName("aws-cert.png")
                .contentType("image/png")
                .status(AiAnalysisStatus.COMPLETED)
                .matchingScore(PASS_SCORE)
                .passed(true)
                .summary("Valid AWS certificate")
                .category("CERTIFICATE")
                .recommendation("PROCEED_TO_INTERVIEW")
                .extractedHighlights(List.of("AWS", "Cloud Architecture"))
                .processingTimeMs(250L)
                .createdAt(NOW)
                .build();

        when(aiAnalysisRecordRepository.findHistory(AiAnalysisStatus.COMPLETED, "image/png", pageable))
                .thenReturn(new PageImpl<>(List.of(record), pageable, 1));

        Page<AiAnalysisHistoryItem> history = assessmentService.getAnalysisHistory(
                AiAnalysisStatus.COMPLETED, "image/png", pageable
        );

        assertThat(history.getTotalElements()).isEqualTo(1);
        AiAnalysisHistoryItem item = history.getContent().getFirst();
        assertThat(item.id()).isEqualTo(RECORD_ID);
        assertThat(item.fileName()).isEqualTo("aws-cert.png");
        assertThat(item.contentType()).isEqualTo("image/png");
        assertThat(item.status()).isEqualTo(AiAnalysisStatus.COMPLETED);
        assertThat(item.category()).isEqualTo("CERTIFICATE");
        assertThat(item.extractedHighlights()).containsExactly("AWS", "Cloud Architecture");
        assertThat(item.processingTimeMs()).isEqualTo(250L);
    }

    private ApplicationDetails sampleApplication() {
        return new ApplicationDetails(
                APP_ID, VACANCY_ID, "Jane Doe", "test@example.com", "+380501112233",
                "https://storage.candidai.ukma.edu.ua/resumes/jane.pdf", ApplicationStatus.APPLIED, null
        );
    }

    private VacancyDetails sampleVacancy() {
        return new VacancyDetails(
                VACANCY_ID, "Java Dev", "Backend", List.of("Java"), List.of(), "Mid"
        );
    }
}
