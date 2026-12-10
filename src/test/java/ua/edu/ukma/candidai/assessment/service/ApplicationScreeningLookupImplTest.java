package ua.edu.ukma.candidai.assessment.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.common.assessment.ScreeningReportView;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationScreeningLookupImplTest {

    private static final UUID APPLICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");

    @Mock
    private AiAnalysisRecordRepository repository;

    @InjectMocks
    private ApplicationScreeningLookupImpl lookup;

    @Test
    @DisplayName("findLatestScreening - should return empty and skip repository for null application id")
    void givenNullApplicationId_findLatestScreening_shouldReturnEmpty() {
        assertThat(lookup.findLatestScreening(null)).isEmpty();

        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("findLatestScreening - should return empty when no screening record exists")
    void givenNoRecord_findLatestScreening_shouldReturnEmpty() {
        when(repository.findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APPLICATION_ID, AiAnalysisRecord.RESUME_SCREENING_CATEGORY)).thenReturn(Optional.empty());

        assertThat(lookup.findLatestScreening(APPLICATION_ID)).isEmpty();
    }

    @Test
    @DisplayName("findLatestScreening - should map the latest screening record into the report view")
    void givenCompletedRecord_findLatestScreening_shouldMapAllFields() {
        AiScreeningResult result = AiScreeningResult.completed(
                APPLICATION_ID, VACANCY_ID, 83, true, "Strong fit",
                List.of("Java"), List.of("Kubernetes"), List.of("Q1"), Instant.parse("2026-12-09T10:00:00Z")
        );
        AiAnalysisRecord record = AiAnalysisRecord.fromScreeningResult(
                UUID.randomUUID(), result, "cv.pdf", "application/pdf", 120L
        );
        when(repository.findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APPLICATION_ID, AiAnalysisRecord.RESUME_SCREENING_CATEGORY)).thenReturn(Optional.of(record));

        ScreeningReportView view = lookup.findLatestScreening(APPLICATION_ID).orElseThrow();

        assertThat(view.matchingScore()).isEqualTo(83);
        assertThat(view.passed()).isTrue();
        assertThat(view.summary()).isEqualTo("Strong fit");
        assertThat(view.strengths()).containsExactly("Java");
        assertThat(view.weaknesses()).containsExactly("Kubernetes");
        assertThat(view.suggestedQuestions()).containsExactly("Q1");
        assertThat(view.status()).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("findLatestScreening - should fall back to empty lists and null status for sparse records")
    void givenSparseRecord_findLatestScreening_shouldUseEmptyListsAndNullStatus() {
        AiAnalysisRecord sparse = mock(AiAnalysisRecord.class);
        when(repository.findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                APPLICATION_ID, AiAnalysisRecord.RESUME_SCREENING_CATEGORY)).thenReturn(Optional.of(sparse));

        ScreeningReportView view = lookup.findLatestScreening(APPLICATION_ID).orElseThrow();

        assertThat(view.status()).isNull();
        assertThat(view.strengths()).isEmpty();
        assertThat(view.weaknesses()).isEmpty();
        assertThat(view.suggestedQuestions()).isEmpty();
    }
}
