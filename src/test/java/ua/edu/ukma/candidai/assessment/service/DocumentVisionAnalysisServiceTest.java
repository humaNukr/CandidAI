package ua.edu.ukma.candidai.assessment.service;

import jakarta.validation.Validation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.config.AssessmentConfig;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.assessment.validation.AiPayloadValidator;
import ua.edu.ukma.candidai.common.util.CommonGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.SAMPLE_JPEG_BYTES;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.SAMPLE_PNG_BYTES;

class DocumentVisionAnalysisServiceTest {

    private static final UUID RECORD_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID APP_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final int EXPECTED_SCORE = 92;

    private ChatModel chatModel;
    private AiAnalysisRecordRepository repository;
    private CommonGenerator commonGenerator;
    private AiPayloadValidator aiPayloadValidator;
    private DocumentVisionAnalysisService service;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        // ChatClient.Builder reads default options from ChatModel; real method avoids null options.
        when(chatModel.getOptions()).thenCallRealMethod();
        repository = mock(AiAnalysisRecordRepository.class);
        when(repository.save(any(AiAnalysisRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        commonGenerator = mock(CommonGenerator.class);
        when(commonGenerator.uuid()).thenReturn(RECORD_ID);
        when(commonGenerator.now()).thenReturn(NOW);
        aiPayloadValidator = new AiPayloadValidator(Validation.buildDefaultValidatorFactory().getValidator());

        ChatClient chatClient = new AssessmentConfig().screeningChatClient(ChatClient.builder(chatModel));
        service = new DocumentVisionAnalysisService(chatClient, repository, commonGenerator, aiPayloadValidator);
    }

    @Test
    @DisplayName("analyzeDocument - should attach media to ChatClient, map entity, and persist COMPLETED record")
    void givenValidImageAndModelResponse_analyzeDocument_shouldAttachMediaAndPersistCompletedRecord() {
        String payloadJson = """
                {
                  "documentCategory": "CERTIFICATE",
                  "matchingScore": 92,
                  "summary": "Official AWS Solutions Architect certificate with valid verification code.",
                  "keySkills": ["AWS", "Cloud Architecture", "Spring Cloud"],
                  "recommendation": "PROCEED_TO_INTERVIEW",
                  "fallback": false
                }
                """;
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(payloadJson)))));

        Resource imageResource = new ByteArrayResource(SAMPLE_PNG_BYTES);
        DocumentAnalysisResult result = service.analyzeDocument(
                imageResource,
                MimeTypeUtils.IMAGE_PNG,
                "aws-cert.png",
                APP_ID,
                VACANCY_ID,
                // Braces in context verify Spring AI template rendering treats user context safely.
                "Verify cloud credentials {senior}"
        );

        assertThat(result.id()).isEqualTo(RECORD_ID);
        assertThat(result.applicationId()).isEqualTo(APP_ID);
        assertThat(result.vacancyId()).isEqualTo(VACANCY_ID);
        assertThat(result.fileName()).isEqualTo("aws-cert.png");
        assertThat(result.contentType()).isEqualTo("image/png");
        assertThat(result.status()).isEqualTo(AiAnalysisStatus.COMPLETED);
        assertThat(result.errorMessage()).isNull();
        assertThat(result.processingTimeMs()).isGreaterThanOrEqualTo(0L);
        assertThat(result.createdAt()).isEqualTo(NOW);

        assertThat(result.analysis().documentCategory()).isEqualTo("CERTIFICATE");
        assertThat(result.analysis().matchingScore()).isEqualTo(EXPECTED_SCORE);
        assertThat(result.analysis().summary()).contains("AWS Solutions Architect");
        assertThat(result.analysis().keySkills()).containsExactly("AWS", "Cloud Architecture", "Spring Cloud");
        assertThat(result.analysis().recommendation()).isEqualTo("PROCEED_TO_INTERVIEW");
        assertThat(result.analysis().fallback()).isFalse();

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        UserMessage userMessage = promptCaptor.getValue().getInstructions().stream()
                .filter(UserMessage.class::isInstance)
                .map(UserMessage.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(userMessage.getText()).contains("aws-cert.png");
        assertThat(userMessage.getText()).contains("Verify cloud credentials {senior}");
        assertThat(userMessage.getMedia()).hasSize(1);
        Media attachedMedia = userMessage.getMedia().getFirst();
        assertThat(attachedMedia.getMimeType()).isEqualTo(MimeTypeUtils.IMAGE_PNG);
        assertThat(attachedMedia.getDataAsByteArray()).isEqualTo(SAMPLE_PNG_BYTES);

        ArgumentCaptor<AiAnalysisRecord> recordCaptor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(repository).save(recordCaptor.capture());
        AiAnalysisRecord saved = recordCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo(AiAnalysisStatus.COMPLETED);
        assertThat(saved.getCategory()).isEqualTo("CERTIFICATE");
        assertThat(saved.getPassed()).isTrue();
        assertThat(saved.getExtractedHighlights()).containsExactly("AWS", "Cloud Architecture", "Spring Cloud");
    }

    @Test
    @DisplayName("analyzeDocument (3-arg) - should analyze standalone image with nullable application/vacancy IDs")
    void givenStandaloneImage_analyzeDocument_shouldUseDefaultsAndPersistRecord() {
        String payloadJson = """
                {
                  "documentCategory": "PORTFOLIO",
                  "matchingScore": 55,
                  "summary": "Basic frontend mockups with limited backend details.",
                  "keySkills": ["HTML", "CSS"],
                  "recommendation": "REVIEW_FURTHER",
                  "fallback": false
                }
                """;
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(payloadJson)))));

        DocumentAnalysisResult result = service.analyzeDocument(
                new ByteArrayResource(SAMPLE_PNG_BYTES),
                MimeTypeUtils.IMAGE_JPEG,
                "   "
        );

        assertThat(result.applicationId()).isNull();
        assertThat(result.vacancyId()).isNull();
        assertThat(result.fileName()).isEqualTo("uploaded-document");
        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.status()).isEqualTo(AiAnalysisStatus.COMPLETED);

        ArgumentCaptor<AiAnalysisRecord> recordCaptor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(repository).save(recordCaptor.capture());
        assertThat(recordCaptor.getValue().getPassed()).isFalse();
    }

    @Test
    @DisplayName("analyzeDocument - should persist and return deterministic FALLBACK when ChatModel throws exception")
    void givenChatModelException_analyzeDocument_shouldReturnAndPersistFallback() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("Gemini API timeout"));

        DocumentAnalysisResult result = service.analyzeDocument(
                new ByteArrayResource(SAMPLE_PNG_BYTES),
                MimeTypeUtils.IMAGE_PNG,
                "diploma.png"
        );

        assertThat(result.id()).isEqualTo(RECORD_ID);
        assertThat(result.fileName()).isEqualTo("diploma.png");
        assertThat(result.contentType()).isEqualTo("image/png");
        assertThat(result.status()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(result.errorMessage()).contains("RuntimeException");
        // Non-validation exception messages are redacted so internal errors do not leak.
        assertThat(result.errorMessage()).doesNotContain("Gemini API timeout");
        assertThat(result.processingTimeMs()).isGreaterThanOrEqualTo(0L);

        assertThat(result.analysis().fallback()).isTrue();
        assertThat(result.analysis().documentCategory()).isEqualTo("UNKNOWN");
        assertThat(result.analysis().matchingScore()).isZero();
        assertThat(result.analysis().keySkills()).isEmpty();
        assertThat(result.analysis().recommendation()).isEqualTo("MANUAL_REVIEW");
        assertThat(result.analysis().summary()).contains("Manual review required");

        ArgumentCaptor<AiAnalysisRecord> recordCaptor = ArgumentCaptor.forClass(AiAnalysisRecord.class);
        verify(repository).save(recordCaptor.capture());
        AiAnalysisRecord saved = recordCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(saved.getPassed()).isFalse();
        assertThat(saved.getErrorMessage()).contains("RuntimeException");
    }

    @Test
    @DisplayName("analyzeDocument - should return FALLBACK when using unconfigured unavailableChatModel")
    void givenUnavailableChatModel_analyzeDocument_shouldReturnAndPersistFallback() {
        ChatModel unavailable = new AssessmentConfig().unavailableChatModel();
        ChatClient chatClient = new AssessmentConfig().screeningChatClient(ChatClient.builder(unavailable));
        DocumentVisionAnalysisService unconfiguredService = new DocumentVisionAnalysisService(
                chatClient, repository, commonGenerator, aiPayloadValidator
        );

        DocumentAnalysisResult result = unconfiguredService.analyzeDocument(
                new ByteArrayResource(SAMPLE_PNG_BYTES),
                MimeTypeUtils.IMAGE_PNG,
                "resume-scan.png"
        );

        assertThat(result.status()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(result.analysis().fallback()).isTrue();
        // IllegalStateException from unavailableChatModel is preserved in errorMessage.
        assertThat(result.errorMessage()).contains("Gemini API key is not configured");
        verify(repository).save(any(AiAnalysisRecord.class));
    }

    @Test
    @DisplayName("analyzeDocument - should return FALLBACK when ChatModel returns invalid payload")
    void givenInvalidPayload_analyzeDocument_shouldReturnAndPersistFallback() {
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(
                        new AssistantMessage("{\"matchingScore\": 150}")
                ))));

        DocumentAnalysisResult result = service.analyzeDocument(
                new ByteArrayResource(SAMPLE_PNG_BYTES),
                MimeTypeUtils.IMAGE_PNG,
                "broken.png"
        );

        assertThat(result.status()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(result.analysis().fallback()).isTrue();
        assertThat(result.errorMessage()).contains("Document category must not be blank");
        verify(repository).save(any(AiAnalysisRecord.class));
    }

    @Test
    @DisplayName("analyzeDocument - should return FALLBACK when ChatModel returns null response")
    void givenNullResponse_analyzeDocument_shouldReturnAndPersistFallback() {
        when(chatModel.call(any(Prompt.class))).thenReturn(null);

        DocumentAnalysisResult result = service.analyzeDocument(
                new ByteArrayResource(SAMPLE_PNG_BYTES),
                MimeTypeUtils.IMAGE_PNG,
                "empty-response.png"
        );

        assertThat(result.status()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(result.analysis().fallback()).isTrue();
        verify(repository).save(any(AiAnalysisRecord.class));
    }

    @Test
    @DisplayName("analyzeDocument - should throw IllegalArgumentException when resource or mimeType is null")
    void givenNullInputs_analyzeDocument_shouldThrowIllegalArgumentException() {
        Resource resource = new ByteArrayResource(SAMPLE_PNG_BYTES);

        assertThatThrownBy(() -> service.analyzeDocument(null, MimeTypeUtils.IMAGE_PNG, "file.png"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("resource");

        assertThatThrownBy(() -> service.analyzeDocument(resource, null, "file.png"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MIME type");

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("analyzeDocument (MultipartFile) - should normalize JPEG alias and generic octet-stream MIME")
    void givenMultipartAliasAndOctetStream_analyzeDocument_shouldNormalizeCanonicalMimeType() {
        String payloadJson = """
                {
                  "documentCategory": "DIPLOMA",
                  "matchingScore": 88,
                  "summary": "Verified university diploma.",
                  "keySkills": ["Computer Science"],
                  "recommendation": "PROCEED_TO_INTERVIEW",
                  "fallback": false
                }
                """;
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(payloadJson)))));
        MockMultipartFile jpgAliasFile = new MockMultipartFile(
                "file", "diploma.jpg", "image/jpg", SAMPLE_JPEG_BYTES
        );
        MockMultipartFile octetStreamJpegFile = new MockMultipartFile(
                "file", "diploma-scan.jpg", MediaType.APPLICATION_OCTET_STREAM_VALUE, SAMPLE_JPEG_BYTES
        );

        DocumentAnalysisResult aliasResult = service.analyzeDocument(jpgAliasFile, APP_ID, VACANCY_ID, null);
        DocumentAnalysisResult octetResult = service.analyzeDocument(octetStreamJpegFile, APP_ID, VACANCY_ID, null);

        // Both image/jpg alias and generic octet-stream normalize to canonical image/jpeg.
        assertThat(aliasResult.contentType()).isEqualTo("image/jpeg");
        assertThat(octetResult.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("analyzeDocument (MultipartFile) - should wrap IOException in UncheckedIOException")
    void givenUnreadableMultipartFile_analyzeDocument_shouldThrowUncheckedIOException() throws IOException {
        MultipartFile unreadableFile = mock(MultipartFile.class);
        when(unreadableFile.isEmpty()).thenReturn(false);
        when(unreadableFile.getInputStream()).thenThrow(new IOException("Disk read failure"));

        assertThatThrownBy(() -> service.analyzeDocument(unreadableFile, APP_ID, VACANCY_ID, null))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("Failed to read uploaded image file");
    }
}
