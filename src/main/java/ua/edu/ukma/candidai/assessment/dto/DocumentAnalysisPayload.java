package ua.edu.ukma.candidai.assessment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Structured result of multimodal AI document/image analysis")
public record DocumentAnalysisPayload(
        @Schema(description = "Detected document category", example = "CERTIFICATE")
        String documentCategory,

        @Schema(description = "Relevance or quality matching score (0 to 100)", example = "86")
        Integer matchingScore,

        @Schema(description = "Concise summary of the visual document contents")
        String summary,

        @Schema(description = "Key skills, technologies, or credentials extracted from the document")
        List<String> keySkills,

        @Schema(description = "Recruiter recommendation based on the document", example = "PROCEED_TO_INTERVIEW")
        String recommendation,

        @Schema(description = "Indicates whether a deterministic fallback was returned due to AI unavailability")
        Boolean fallback
) {
    private static final int MIN_SCORE = 0;
    private static final int MAX_SCORE = 100;
    private static final String FALLBACK_CATEGORY = "UNKNOWN";
    private static final String FALLBACK_RECOMMENDATION = "MANUAL_REVIEW";
    private static final String FALLBACK_SUMMARY
            = "Automated visual document analysis is temporarily unavailable. Manual review required.";

    public DocumentAnalysisPayload {
        keySkills = keySkills != null ? List.copyOf(keySkills) : List.of();
        fallback = Boolean.TRUE.equals(fallback);
    }

    public static DocumentAnalysisPayload createFallback() {
        return new DocumentAnalysisPayload(
                FALLBACK_CATEGORY,
                MIN_SCORE,
                FALLBACK_SUMMARY,
                List.of(),
                FALLBACK_RECOMMENDATION,
                true
        );
    }

    public DocumentAnalysisPayload asCompleted() {
        return new DocumentAnalysisPayload(
                documentCategory.trim(),
                matchingScore,
                summary.trim(),
                keySkills,
                recommendation.trim(),
                false
        );
    }

    public void validate() {
        if (documentCategory == null || documentCategory.isBlank()) {
            throw new IllegalStateException("Document category must not be blank");
        }
        if (matchingScore == null || matchingScore < MIN_SCORE || matchingScore > MAX_SCORE) {
            throw new IllegalStateException("Matching score must be between 0 and 100: " + matchingScore);
        }
        if (summary == null || summary.isBlank()) {
            throw new IllegalStateException("Summary must not be blank");
        }
        if (recommendation == null || recommendation.isBlank()) {
            throw new IllegalStateException("Recommendation must not be blank");
        }
    }
}
