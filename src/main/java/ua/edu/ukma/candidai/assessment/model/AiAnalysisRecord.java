package ua.edu.ukma.candidai.assessment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.ScreeningStatus;

@Entity
@Table(name = "ai_analysis_records")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class AiAnalysisRecord {

    public static final String RESUME_SCREENING_CATEGORY = "RESUME_SCREENING";

    @Id
    @EqualsAndHashCode.Include
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "application_id")
    private UUID applicationId;

    @Column(name = "vacancy_id")
    private UUID vacancyId;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AiAnalysisStatus status;

    @Column(name = "matching_score")
    private Integer matchingScore;

    @Column(name = "passed")
    private Boolean passed;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "category", length = 128)
    private String category;

    @Column(name = "recommendation", columnDefinition = "TEXT")
    private String recommendation;

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "strengths", columnDefinition = "TEXT")
    private List<String> strengths = List.of();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "weaknesses", columnDefinition = "TEXT")
    private List<String> weaknesses = List.of();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "suggested_questions", columnDefinition = "TEXT")
    private List<String> suggestedQuestions = List.of();

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "extracted_highlights", columnDefinition = "TEXT")
    private List<String> extractedHighlights = List.of();

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "processing_time_ms", nullable = false)
    private Long processingTimeMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        // Ensure non-null defaults when entities are persisted directly without builder.
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (processingTimeMs == null) {
            processingTimeMs = 0L;
        }
        strengths = immutableOrEmpty(strengths);
        weaknesses = immutableOrEmpty(weaknesses);
        suggestedQuestions = immutableOrEmpty(suggestedQuestions);
        extractedHighlights = immutableOrEmpty(extractedHighlights);
    }

    public static AiAnalysisRecord fromScreeningResult(
            UUID id,
            AiScreeningResult result,
            String fileName,
            String contentType,
            long processingTimeMs
    ) {
        AiAnalysisStatus mappedStatus = mapToAnalysisStatus(result.status());
        return AiAnalysisRecord.builder()
                .id(id)
                .applicationId(result.applicationId())
                .vacancyId(result.vacancyId())
                .fileName(fileName)
                .contentType(contentType)
                .status(mappedStatus)
                .matchingScore(result.matchingScore())
                .passed(result.passed())
                .summary(result.summary())
                .category(RESUME_SCREENING_CATEGORY)
                .strengths(immutableOrEmpty(result.strengths()))
                .weaknesses(immutableOrEmpty(result.weaknesses()))
                .suggestedQuestions(immutableOrEmpty(result.suggestedQuestions()))
                .extractedHighlights(List.of())
                .errorMessage(result.errorMessage())
                .processingTimeMs(Math.max(0L, processingTimeMs))
                .createdAt(result.evaluatedAt())
                .build();
    }

    public AiScreeningResult toScreeningResult() {
        return new AiScreeningResult(
                applicationId,
                vacancyId,
                mapToScreeningStatus(status),
                matchingScore,
                passed,
                summary,
                immutableOrEmpty(strengths),
                immutableOrEmpty(weaknesses),
                immutableOrEmpty(suggestedQuestions),
                errorMessage,
                createdAt
        );
    }

    private static AiAnalysisStatus mapToAnalysisStatus(ScreeningStatus screeningStatus) {
        // Screening only produces COMPLETED or FAILED; FALLBACK is reserved for vision analysis.
        if (screeningStatus == ScreeningStatus.COMPLETED) {
            return AiAnalysisStatus.COMPLETED;
        }
        return AiAnalysisStatus.FAILED;
    }

    private static ScreeningStatus mapToScreeningStatus(AiAnalysisStatus analysisStatus) {
        if (analysisStatus == AiAnalysisStatus.COMPLETED) {
            return ScreeningStatus.COMPLETED;
        }
        return ScreeningStatus.FAILED;
    }

    private static List<String> immutableOrEmpty(List<String> values) {
        return values != null ? List.copyOf(values) : List.of();
    }
}
