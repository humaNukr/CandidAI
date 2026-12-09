package ua.edu.ukma.candidai.assessment.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisPayload;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.assessment.validation.AiPayloadValidator;
import ua.edu.ukma.candidai.assessment.validation.ImageFormat;
import ua.edu.ukma.candidai.common.util.CommonGenerator;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentVisionAnalysisService {

    private static final int PASSING_SCORE_THRESHOLD = 60;
    private static final int MAX_FILE_NAME_LENGTH = 255;
    private static final String DEFAULT_FILE_NAME = "uploaded-document";
    private static final String DEFAULT_CONTEXT = "General candidate document screening.";
    private static final String VISION_PROMPT_TEMPLATE = """
            Analyze the attached candidate image/document for HR technical recruiting.
            File name: {fileName}
            Additional context: {additionalContext}

            Instructions:
            1. Classify documentCategory (e.g. RESUME, CERTIFICATE, DIPLOMA, PORTFOLIO, CODE_SAMPLE, OTHER).
            2. Assign matchingScore as an integer from 0 to 100 reflecting professional relevance and quality.
            3. Write a concise summary (2-3 sentences) of what is shown in the document.
            4. Extract keySkills or verifiable credentials visible in the image as a list of strings.
            5. Provide a clear recommendation (e.g. PROCEED_TO_INTERVIEW, REVIEW_FURTHER, REJECT).
            6. Set fallback to false.
            """;

    private final ChatClient screeningChatClient;
    private final AiAnalysisRecordRepository aiAnalysisRecordRepository;
    private final CommonGenerator commonGenerator;
    private final AiPayloadValidator aiPayloadValidator;

    public DocumentAnalysisResult analyzeDocument(
            MultipartFile file,
            UUID applicationId,
            UUID vacancyId,
            String additionalContext
    ) {
        try {
            // Re-verify magic bytes and MIME type at service boundary, not just controller validation.
            ImageFormat imageFormat = ImageFormat.resolve(file);
            return analyzeDocument(
                    new ByteArrayResource(file.getBytes()),
                    imageFormat.getSpringMimeType(),
                    file.getOriginalFilename(),
                    applicationId,
                    vacancyId,
                    additionalContext
            );
        // Wrap IOException as UncheckedIOException so web controllers can map unreadable uploads uniformly.
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read uploaded image file", ex);
        }
    }

    public DocumentAnalysisResult analyzeDocument(
            Resource resource,
            MimeType mimeType,
            String fileName
    ) {
        return analyzeDocument(resource, mimeType, fileName, null, null, null);
    }

    public DocumentAnalysisResult analyzeDocument(
            Resource resource,
            MimeType mimeType,
            String fileName,
            UUID applicationId,
            UUID vacancyId,
            String additionalContext
    ) {
        if (resource == null) {
            throw new IllegalArgumentException("Document resource must not be null");
        }
        if (mimeType == null) {
            throw new IllegalArgumentException("Document MIME type must not be null");
        }

        // Sanitize blank or overly long names to fit the 255-char DB column and keep prompts readable.
        String effectiveFileName = normalizeFileName(fileName);
        String effectiveContext = (additionalContext != null && !additionalContext.isBlank())
                ? additionalContext.trim()
                : DEFAULT_CONTEXT;
        String normalizedContentType = mimeType.toString().toLowerCase(Locale.ROOT);

        long startNanos = System.nanoTime();
        try {
            log.info("Sending multimodal document analysis request for file='{}', contentType='{}'",
                    effectiveFileName, mimeType);

            DocumentAnalysisPayload rawPayload = aiPayloadValidator.validateOrThrow(
                    screeningChatClient.prompt()
                            .user(userSpec -> userSpec
                                    .text(VISION_PROMPT_TEMPLATE)
                                    .param("fileName", effectiveFileName)
                                    .param("additionalContext", effectiveContext)
                                    // Attach image bytes alongside prompt text for multimodal Gemini vision inspection.
                                    .media(mimeType, resource))
                            .call()
                            .entity(DocumentAnalysisPayload.class)
            );

            // Normalize trimmed text and force fallback=false regardless of raw model output.
            DocumentAnalysisPayload completedPayload = rawPayload.asCompleted();
            long processingTimeMs = elapsedMillis(startNanos);

            log.info("Completed multimodal analysis for file='{}': category={}, score={}/100, durationMs={}",
                    effectiveFileName,
                    completedPayload.documentCategory(),
                    completedPayload.matchingScore(),
                    processingTimeMs);

            AiAnalysisRecord record = AiAnalysisRecord.builder()
                    .id(commonGenerator.uuid())
                    .applicationId(applicationId)
                    .vacancyId(vacancyId)
                    .fileName(effectiveFileName)
                    .contentType(normalizedContentType)
                    .status(AiAnalysisStatus.COMPLETED)
                    .matchingScore(completedPayload.matchingScore())
                    // Enforce passing threshold (>= 60) server-side instead of trusting an LLM boolean
                    // (resume screening in GeminiAiScreeningService, by contrast, uses the LLM's flag).
                    .passed(completedPayload.matchingScore() >= PASSING_SCORE_THRESHOLD)
                    .summary(completedPayload.summary())
                    .category(completedPayload.documentCategory())
                    .recommendation(completedPayload.recommendation())
                    // Vision analyses store extracted skills in extractedHighlights; resume lists stay empty.
                    .strengths(List.of())
                    .weaknesses(List.of())
                    .suggestedQuestions(List.of())
                    .extractedHighlights(completedPayload.keySkills())
                    .processingTimeMs(processingTimeMs)
                    .createdAt(commonGenerator.now())
                    .build();

            AiAnalysisRecord saved = aiAnalysisRecordRepository.save(record);
            return DocumentAnalysisResult.fromRecord(saved, completedPayload);
        // Persist a deterministic FALLBACK record on any AI/validation error to preserve audit history.
        } catch (Exception ex) {
            long processingTimeMs = elapsedMillis(startNanos);
            String errorMessage = toSafeErrorMessage(ex);
            log.error("Multimodal analysis failed for file='{}' after {} ms: {}",
                    effectiveFileName, processingTimeMs, ex.getMessage(), ex);

            DocumentAnalysisPayload fallbackPayload = DocumentAnalysisPayload.createFallback();
            AiAnalysisRecord fallbackRecord = AiAnalysisRecord.builder()
                    .id(commonGenerator.uuid())
                    .applicationId(applicationId)
                    .vacancyId(vacancyId)
                    .fileName(effectiveFileName)
                    .contentType(normalizedContentType)
                    .status(AiAnalysisStatus.FALLBACK)
                    .matchingScore(fallbackPayload.matchingScore())
                    .passed(false)
                    .summary(fallbackPayload.summary())
                    .category(fallbackPayload.documentCategory())
                    .recommendation(fallbackPayload.recommendation())
                    .strengths(List.of())
                    .weaknesses(List.of())
                    .suggestedQuestions(List.of())
                    .extractedHighlights(fallbackPayload.keySkills())
                    .errorMessage(errorMessage)
                    .processingTimeMs(processingTimeMs)
                    .createdAt(commonGenerator.now())
                    .build();

            AiAnalysisRecord saved = aiAnalysisRecordRepository.save(fallbackRecord);
            return DocumentAnalysisResult.fromRecord(saved, fallbackPayload);
        }
    }

    private String normalizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return DEFAULT_FILE_NAME;
        }
        String trimmed = fileName.trim();
        return trimmed.length() > MAX_FILE_NAME_LENGTH
                ? trimmed.substring(0, MAX_FILE_NAME_LENGTH)
                : trimmed;
    }

    private String toSafeErrorMessage(Exception ex) {
        // Expose validation messages (IllegalStateException) but hide raw exception internals.
        if (ex instanceof IllegalStateException) {
            return "AI document vision analysis failed: " + ex.getMessage();
        }
        return "AI document vision analysis failed (" + ex.getClass().getSimpleName() + ").";
    }

    private long elapsedMillis(long startNanos) {
        return Math.max(0L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
    }
}
