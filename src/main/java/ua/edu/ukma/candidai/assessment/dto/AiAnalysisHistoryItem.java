package ua.edu.ukma.candidai.assessment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;

@Schema(description = "Persisted AI analysis history record")
public record AiAnalysisHistoryItem(
        @Schema(description = "Analysis record ID", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID id,

        @Schema(description = "Associated application ID, if applicable")
        UUID applicationId,

        @Schema(description = "Associated vacancy ID, if applicable")
        UUID vacancyId,

        @Schema(description = "Analyzed file name", example = "certificate.png")
        String fileName,

        @Schema(description = "MIME content type of the analyzed artifact", example = "image/png")
        String contentType,

        @Schema(description = "Analysis processing status", example = "COMPLETED")
        AiAnalysisStatus status,

        @Schema(description = "Matching score (0 to 100)", example = "87")
        Integer matchingScore,

        @Schema(description = "Whether the candidate passed screening", example = "true")
        Boolean passed,

        @Schema(description = "Concise AI evaluation summary")
        String summary,

        @Schema(description = "Document or analysis category", example = "CERTIFICATE")
        String category,

        @Schema(description = "Hiring or review recommendation", example = "PROCEED_TO_INTERVIEW")
        String recommendation,

        @Schema(description = "Identified candidate strengths")
        List<String> strengths,

        @Schema(description = "Identified candidate weaknesses")
        List<String> weaknesses,

        @Schema(description = "Suggested technical interview questions")
        List<String> suggestedQuestions,

        @Schema(description = "Key skills or highlights extracted from the document")
        List<String> extractedHighlights,

        @Schema(description = "Error details when analysis failed or used fallback")
        String errorMessage,

        @Schema(description = "Processing duration in milliseconds", example = "412")
        long processingTimeMs,

        @Schema(description = "Record creation timestamp", example = "2026-12-01T10:30:00Z")
        Instant createdAt
) {
    public static AiAnalysisHistoryItem fromRecord(AiAnalysisRecord record) {
        return new AiAnalysisHistoryItem(
                record.getId(),
                record.getApplicationId(),
                record.getVacancyId(),
                record.getFileName(),
                record.getContentType(),
                record.getStatus(),
                record.getMatchingScore(),
                record.getPassed(),
                record.getSummary(),
                record.getCategory(),
                record.getRecommendation(),
                record.getStrengths() != null ? List.copyOf(record.getStrengths()) : List.of(),
                record.getWeaknesses() != null ? List.copyOf(record.getWeaknesses()) : List.of(),
                record.getSuggestedQuestions() != null ? List.copyOf(record.getSuggestedQuestions()) : List.of(),
                record.getExtractedHighlights() != null ? List.copyOf(record.getExtractedHighlights()) : List.of(),
                record.getErrorMessage(),
                record.getProcessingTimeMs() != null ? record.getProcessingTimeMs() : 0L,
                record.getCreatedAt()
        );
    }
}
