package ua.edu.ukma.candidai.assessment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;

@Schema(description = "Persisted multimodal document analysis response")
public record DocumentAnalysisResult(
        @Schema(description = "Persisted AI analysis record ID")
        UUID id,

        @Schema(description = "Optional associated application ID")
        UUID applicationId,

        @Schema(description = "Optional associated vacancy ID")
        UUID vacancyId,

        @Schema(description = "Original uploaded file name", example = "aws-certificate.png")
        String fileName,

        @Schema(description = "Uploaded file MIME type", example = "image/png")
        String contentType,

        @Schema(description = "Processing status (COMPLETED or FALLBACK)", example = "COMPLETED")
        AiAnalysisStatus status,

        @Schema(description = "Structured document analysis payload")
        DocumentAnalysisPayload analysis,

        @Schema(description = "Error message when fallback was triggered")
        String errorMessage,

        @Schema(description = "Model processing time in milliseconds", example = "520")
        long processingTimeMs,

        @Schema(description = "Analysis creation timestamp", example = "2026-12-01T10:30:00Z")
        Instant createdAt
) {
    public static DocumentAnalysisResult fromRecord(
            AiAnalysisRecord record,
            DocumentAnalysisPayload payload
    ) {
        return new DocumentAnalysisResult(
                record.getId(),
                record.getApplicationId(),
                record.getVacancyId(),
                record.getFileName(),
                record.getContentType(),
                record.getStatus(),
                payload,
                record.getErrorMessage(),
                record.getProcessingTimeMs() != null ? record.getProcessingTimeMs() : 0L,
                record.getCreatedAt()
        );
    }
}
