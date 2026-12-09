package ua.edu.ukma.candidai.assessment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Schema(description = "Structured result of multimodal AI document/image analysis")
public record DocumentAnalysisPayload(
        @NotBlank(message = "Document category must not be blank")
        @Size(max = MAX_CATEGORY_LENGTH, message = "Document category must not exceed 128 characters")
        @Schema(description = "Detected document category", example = "CERTIFICATE")
        String documentCategory,

        @NotNull(message = "Matching score must be between 0 and 100")
        @Min(value = MIN_SCORE, message = "Matching score must be between 0 and 100")
        @Max(value = MAX_SCORE, message = "Matching score must be between 0 and 100")
        @Schema(description = "Relevance or quality matching score (0 to 100)", example = "86")
        Integer matchingScore,

        @NotBlank(message = "Summary must not be blank")
        @Schema(description = "Concise summary of the visual document contents")
        String summary,

        @Schema(description = "Key skills, technologies, or credentials extracted from the document")
        List<@NotBlank(message = "Key skill must not be blank") String> keySkills,

        @NotBlank(message = "Recommendation must not be blank")
        @Schema(description = "Recruiter recommendation based on the document", example = "PROCEED_TO_INTERVIEW")
        String recommendation,

        @Schema(description = "Indicates whether a deterministic fallback was returned due to AI unavailability")
        Boolean fallback
) {
    private static final int MIN_SCORE = 0;
    private static final int MAX_SCORE = 100;
    private static final int MAX_CATEGORY_LENGTH = 128;
    private static final String FALLBACK_CATEGORY = "UNKNOWN";
    private static final String FALLBACK_RECOMMENDATION = "MANUAL_REVIEW";
    private static final String FALLBACK_SUMMARY
            = "Automated visual document analysis is temporarily unavailable. Manual review required.";

    public DocumentAnalysisPayload {
        // Copy without List.copyOf so null list items are caught cleanly by Bean Validation.
        keySkills = keySkills != null ? Collections.unmodifiableList(new ArrayList<>(keySkills)) : List.of();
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
        // Normalize whitespace and guarantee fallback=false for validated model responses.
        return new DocumentAnalysisPayload(
                documentCategory.trim(),
                matchingScore,
                summary.trim(),
                keySkills,
                recommendation.trim(),
                false
        );
    }
}
