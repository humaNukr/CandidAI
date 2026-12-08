package ua.edu.ukma.candidai.assessment.model;

import jakarta.validation.Validation;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisPayload;
import ua.edu.ukma.candidai.assessment.validation.AiPayloadValidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StringListJsonConverterTest {

    private static final int INVALID_HIGH_SCORE = 101;
    private static final int VALID_SCORE = 80;

    private final StringListJsonConverter converter = new StringListJsonConverter();
    private final AiPayloadValidator payloadValidator = new AiPayloadValidator(
            Validation.buildDefaultValidatorFactory().getValidator()
    );

    @Test
    @DisplayName("convertToDatabaseColumn and convertToEntityAttribute - should round-trip string lists")
    void givenStringList_convertRoundTrip_shouldPreserveElements() {
        List<String> input = List.of("Java 25", "Spring AI", "PostgreSQL");

        String json = converter.convertToDatabaseColumn(input);
        List<String> restored = converter.convertToEntityAttribute(json);

        assertThat(json).isEqualTo("[\"Java 25\",\"Spring AI\",\"PostgreSQL\"]");
        assertThat(restored).containsExactly("Java 25", "Spring AI", "PostgreSQL");
    }

    @Test
    @DisplayName("converter - should handle null, empty, blank, and malformed values safely")
    void givenEdgeCaseInputs_converter_shouldReturnEmptyDefaults() {
        assertThat(converter.convertToDatabaseColumn(null)).isEqualTo("[]");
        assertThat(converter.convertToDatabaseColumn(List.of())).isEqualTo("[]");
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToEntityAttribute("   ")).isEmpty();
        // Malformed DB JSON degrades to an empty list rather than failing entity hydration.
        assertThat(converter.convertToEntityAttribute("not-json{")).isEmpty();
    }

    @Test
    @DisplayName("AiAnalysisRecord.prePersist - should initialize defaults for id, timestamps, and lists")
    void givenRecordWithNullDefaults_prePersist_shouldInitializeRequiredFields() {
        AiAnalysisRecord record = new AiAnalysisRecord();
        record.setStatus(AiAnalysisStatus.FALLBACK);
        record.setStrengths(null);
        record.setWeaknesses(null);
        record.setSuggestedQuestions(null);
        record.setExtractedHighlights(null);

        // Direct invocation simulates JPA @PrePersist without requiring a database context.
        record.prePersist();

        assertThat(record.getId()).isNotNull();
        assertThat(record.getCreatedAt()).isNotNull();
        assertThat(record.getProcessingTimeMs()).isZero();
        assertThat(record.getStrengths()).isEmpty();
        assertThat(record.getWeaknesses()).isEmpty();
        assertThat(record.getSuggestedQuestions()).isEmpty();
        assertThat(record.getExtractedHighlights()).isEmpty();
    }

    @Test
    @DisplayName("AiPayloadValidator.validateOrThrow - should reject invalid score or blank fields")
    void givenInvalidPayloads_validateOrThrow_shouldThrowIllegalStateException() {
        DocumentAnalysisPayload badScore = new DocumentAnalysisPayload(
                "CERTIFICATE", INVALID_HIGH_SCORE, "Summary", List.of(), "PROCEED", false
        );
        DocumentAnalysisPayload blankSummary = new DocumentAnalysisPayload(
                "CERTIFICATE", VALID_SCORE, "  ", List.of(), "PROCEED", false
        );
        DocumentAnalysisPayload blankRecommendation = new DocumentAnalysisPayload(
                "CERTIFICATE", VALID_SCORE, "Summary", List.of(), "", false
        );

        assertThatThrownBy(() -> payloadValidator.validateOrThrow(badScore))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Matching score");
        assertThatThrownBy(() -> payloadValidator.validateOrThrow(blankSummary))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Summary");
        assertThatThrownBy(() -> payloadValidator.validateOrThrow(blankRecommendation))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Recommendation");
    }
}
