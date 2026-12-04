package ua.edu.ukma.candidai.recruitment.batch;

public record ApplicationExportRow(
        String applicationId,
        String vacancyId,
        String vacancyTitle,
        String candidateName,
        String maskedEmail,
        String status,
        String matchingScore,
        String appliedAt
) {
}
