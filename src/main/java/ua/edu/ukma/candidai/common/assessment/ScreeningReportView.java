package ua.edu.ukma.candidai.common.assessment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Modulith-safe read projection of the latest AI screening record for an application.
 */
public record ScreeningReportView(
        UUID applicationId,
        String status,
        Integer matchingScore,
        Boolean passed,
        String summary,
        List<String> strengths,
        List<String> weaknesses,
        List<String> suggestedQuestions,
        String errorMessage,
        Instant evaluatedAt
) {
}
