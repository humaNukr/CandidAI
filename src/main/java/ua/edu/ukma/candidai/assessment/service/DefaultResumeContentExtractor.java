package ua.edu.ukma.candidai.assessment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.assessment.service.parser.ResumeParsingService;
import ua.edu.ukma.candidai.common.storage.FileStorageService;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultResumeContentExtractor implements ResumeContentExtractor {

    private final FileStorageService fileStorageService;
    private final ResumeParsingService resumeParsingService;

    @Override
    public String extractText(String resumeUrl, String candidateName) {
        log.info("Extracting resume content for candidate {} from source {}", candidateName, resumeUrl);

        if (resumeUrl == null || resumeUrl.isBlank()) {
            return generateFallbackSummary(candidateName, resumeUrl);
        }

        String fileName = extractFileName(resumeUrl);
        String parsedText = tryExtractTextFromStorage(fileName);
        if (parsedText != null && !parsedText.isBlank()) {
            log.info("Successfully extracted text from uploaded resume for candidate {}", candidateName);
            return parsedText;
        }

        // Storage lookup uses only the last path segment of the URL, i.e. the stored file name.
        // Provide baseline profile text so AI screening still works when storage lacks the file.
        return generateFallbackSummary(candidateName, resumeUrl);
    }

    private String tryExtractTextFromStorage(String fileName) {
        try {
            Resource resource = fileStorageService.loadFileAsResource(fileName);
            String contentType = determineContentType(fileName);
            return parseResource(resource, contentType);
        } catch (Exception ex) {
            log.warn("Could not parse file from storage '{}'. Using fallback summary.", fileName, ex);
            return null;
        }
    }

    private String parseResource(Resource resource, String contentType) throws IOException {
        try (InputStream inputStream = resource.getInputStream()) {
            return resumeParsingService.parse(inputStream, contentType);
        }
    }

    private String extractFileName(String resumeUrl) {
        if (resumeUrl.contains("/")) {
            return resumeUrl.substring(resumeUrl.lastIndexOf('/') + 1);
        }
        return resumeUrl;
    }

    private String determineContentType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        return MediaType.APPLICATION_PDF_VALUE;
    }

    /**
     * Used when the resume file cannot be read. It deliberately contains no invented experience or skills,
     * so the AI screening scores the candidate on the absence of data instead of fabricated content.
     * Business consequence: with no skills to match, the model will almost certainly return a low score and
     * passed=false, so AssessmentServiceImpl auto-REJECTS the application. REJECTED is terminal, so a missing
     * or unreadable file effectively ends the application; re-running screening cannot revive it.
     */
    private String generateFallbackSummary(String candidateName, String resumeUrl) {
        return """
                Candidate Name: %s
                Resume Source: %s
                Resume Content: UNAVAILABLE - the resume file could not be retrieved or parsed.
                No skills or experience could be extracted; evaluate only on the information above.
                """.formatted(candidateName, resumeUrl);
    }
}
