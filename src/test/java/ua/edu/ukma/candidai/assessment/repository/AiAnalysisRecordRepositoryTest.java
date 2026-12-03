package ua.edu.ukma.candidai.assessment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.common.testcontainers.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.liquibase.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class AiAnalysisRecordRepositoryTest {

    private static final int SCORE_HIGH = 90;
    private static final int SCORE_MEDIUM = 74;
    private static final long DURATION_FAST_MS = 180L;
    private static final long DURATION_SLOW_MS = 450L;

    @Autowired
    private AiAnalysisRecordRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("save and findTopByApplicationIdOrderByCreatedAtDesc - should persist JSON lists and return latest")
    void givenMultipleRecordsForApplication_findTop_shouldReturnLatestWithJsonFields() {
        UUID applicationId = UUID.randomUUID();
        UUID vacancyId = UUID.randomUUID();
        Instant earlier = Instant.parse("2026-12-01T08:00:00Z");
        Instant later = Instant.parse("2026-12-01T09:00:00Z");

        AiAnalysisRecord first = AiAnalysisRecord.builder()
                .id(UUID.randomUUID())
                .applicationId(applicationId)
                .vacancyId(vacancyId)
                .fileName("cv-v1.pdf")
                .contentType("application/pdf")
                .status(AiAnalysisStatus.COMPLETED)
                .matchingScore(SCORE_MEDIUM)
                .passed(true)
                .summary("Initial screening")
                .category("RESUME_SCREENING")
                .strengths(List.of("Java"))
                .weaknesses(List.of("Docker"))
                .suggestedQuestions(List.of("Explain JPA"))
                .extractedHighlights(List.of())
                .processingTimeMs(DURATION_FAST_MS)
                .createdAt(earlier)
                .build();

        AiAnalysisRecord latest = AiAnalysisRecord.builder()
                .id(UUID.randomUUID())
                .applicationId(applicationId)
                .vacancyId(vacancyId)
                .fileName("cv-v2.pdf")
                .contentType("application/pdf")
                .status(AiAnalysisStatus.COMPLETED)
                .matchingScore(SCORE_HIGH)
                .passed(true)
                .summary("Updated strong screening")
                .category("RESUME_SCREENING")
                .strengths(List.of("Java 25", "Spring AI"))
                .weaknesses(List.of("Kubernetes"))
                .suggestedQuestions(List.of("How does ChatClient work?"))
                .extractedHighlights(List.of("Spring Boot 4"))
                .processingTimeMs(DURATION_SLOW_MS)
                .createdAt(later)
                .build();

        repository.saveAll(List.of(first, latest));
        entityManager.flush();
        entityManager.clear();

        Optional<AiAnalysisRecord> found = repository.findTopByApplicationIdOrderByCreatedAtDesc(applicationId);

        assertThat(found).isPresent();
        assertThat(found.get().getFileName()).isEqualTo("cv-v2.pdf");
        assertThat(found.get().getMatchingScore()).isEqualTo(SCORE_HIGH);
        assertThat(found.get().getStrengths()).containsExactly("Java 25", "Spring AI");
        assertThat(found.get().getWeaknesses()).containsExactly("Kubernetes");
        assertThat(found.get().getSuggestedQuestions()).containsExactly("How does ChatClient work?");
        assertThat(found.get().getExtractedHighlights()).containsExactly("Spring Boot 4");
        assertThat(repository.findAllByApplicationIdOrderByCreatedAtDesc(applicationId)).hasSize(2);
    }

    @Test
    @DisplayName("findHistory - should support pagination and filtering by status and contentType")
    void givenDiverseRecords_findHistory_shouldFilterAndPaginateCorrectly() {
        Instant baseTime = Instant.parse("2026-12-01T10:00:00Z");

        AiAnalysisRecord pngCompleted = record(
                "cert-1.png", "image/png", AiAnalysisStatus.COMPLETED, SCORE_HIGH, baseTime
        );
        AiAnalysisRecord pngFallback = record(
                "cert-2.png", "image/png", AiAnalysisStatus.FALLBACK, 0, baseTime.plusSeconds(10)
        );
        AiAnalysisRecord jpegCompleted = record(
                "portfolio.jpg", "image/jpeg", AiAnalysisStatus.COMPLETED, SCORE_MEDIUM, baseTime.plusSeconds(20)
        );
        AiAnalysisRecord pdfFailed = record(
                "cv.pdf", "application/pdf", AiAnalysisStatus.FAILED, null, baseTime.plusSeconds(30)
        );

        repository.saveAll(List.of(pngCompleted, pngFallback, jpegCompleted, pdfFailed));
        entityManager.flush();
        entityManager.clear();

        PageRequest latestFirstPage = PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<AiAnalysisRecord> allPage = repository.findHistory(null, null, latestFirstPage);
        assertThat(allPage.getTotalElements()).isEqualTo(4);
        assertThat(allPage.getContent()).extracting(AiAnalysisRecord::getFileName)
                .containsExactly("cv.pdf", "portfolio.jpg");

        Page<AiAnalysisRecord> completedOnly = repository.findHistory(
                AiAnalysisStatus.COMPLETED, null, PageRequest.of(0, 10)
        );
        assertThat(completedOnly.getTotalElements()).isEqualTo(2);
        assertThat(completedOnly.getContent()).extracting(AiAnalysisRecord::getFileName)
                .containsExactlyInAnyOrder("cert-1.png", "portfolio.jpg");

        Page<AiAnalysisRecord> pngOnly = repository.findHistory(
                null, " IMAGE/PNG ", PageRequest.of(0, 10)
        );
        assertThat(pngOnly.getTotalElements()).isEqualTo(2);

        Page<AiAnalysisRecord> pngFallbackOnly = repository.findHistory(
                AiAnalysisStatus.FALLBACK, "image/png", PageRequest.of(0, 10)
        );
        assertThat(pngFallbackOnly.getTotalElements()).isEqualTo(1);
        assertThat(pngFallbackOnly.getContent().getFirst().getFileName()).isEqualTo("cert-2.png");
    }

    private AiAnalysisRecord record(
            String fileName,
            String contentType,
            AiAnalysisStatus status,
            Integer score,
            Instant createdAt
    ) {
        return AiAnalysisRecord.builder()
                .id(UUID.randomUUID())
                .fileName(fileName)
                .contentType(contentType)
                .status(status)
                .matchingScore(score)
                .passed(score != null && score >= SCORE_MEDIUM)
                .summary("Summary for " + fileName)
                .category("CERTIFICATE")
                .recommendation(status == AiAnalysisStatus.FALLBACK ? "MANUAL_REVIEW" : "PROCEED_TO_INTERVIEW")
                .extractedHighlights(List.of("Java"))
                .processingTimeMs(DURATION_FAST_MS)
                .createdAt(createdAt)
                .build();
    }
}
