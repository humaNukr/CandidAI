package ua.edu.ukma.candidai.integration;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.MimeTypeUtils;
import tools.jackson.databind.ObjectMapper;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisPayload;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.common.wiremock.ExternalServicesStubConfiguration.TestStubChatModel;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.*;

@IntegrationTest
class DocumentVisionAnalysisIntegrationTest {

    private static final String ANALYZE_DOCUMENT_URL = "/api/v1/assessments/analyze-document";
    private static final String HISTORY_URL = "/api/v1/assessments/history";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestStubChatModel stubChatModel;

    @Autowired
    private AiAnalysisRecordRepository aiAnalysisRecordRepository;

    @BeforeEach
    void setUp() {
        stubChatModel.resetToDefault();
        aiAnalysisRecordRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        aiAnalysisRecordRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("POST /analyze-document & GET /history - should persist vision analysis and filter from PostgreSQL")
    void givenValidImageUpload_analyzeDocumentAndGetHistory_shouldPersistAndFilterFromPostgres() throws Exception {
        stubChatModel.stubResponseJson(aValidVisionPayloadJson());
        MockMultipartFile pngFile = aValidPngFile();
        DocumentAnalysisResult expectedResponse = aCompletedDocumentResult();

        MvcResult uploadResult = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(pngFile))
                .andExpect(status().isOk())
                .andReturn();

        DocumentAnalysisResult actualResponse = parseResponse(objectMapper, uploadResult, DocumentAnalysisResult.class);
        assertThat(actualResponse)
                .usingRecursiveComparison()
                .ignoringFields("id", "processingTimeMs", "createdAt")
                .isEqualTo(expectedResponse);
        assertThat(actualResponse.id()).isNotNull();
        assertThat(actualResponse.processingTimeMs()).isGreaterThanOrEqualTo(0L);
        assertThat(actualResponse.createdAt()).isNotNull();

        assertThat(stubChatModel.getCallCount()).isEqualTo(1);
        Prompt capturedPrompt = stubChatModel.getLastPrompt();
        assertThat(capturedPrompt).isNotNull();
        UserMessage userMessage = capturedPrompt.getInstructions().stream()
                .filter(UserMessage.class::isInstance)
                .map(UserMessage.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(userMessage.getMedia()).hasSize(1);
        Media attachedMedia = userMessage.getMedia().getFirst();
        assertThat(attachedMedia.getMimeType()).isEqualTo(MimeTypeUtils.IMAGE_PNG);
        assertThat(attachedMedia.getDataAsByteArray()).isEqualTo(SAMPLE_IMAGE_BYTES);

        AiAnalysisRecord persisted = aiAnalysisRecordRepository.findById(actualResponse.id()).orElseThrow();
        assertThat(persisted)
                .usingRecursiveComparison()
                .ignoringFields("id", "processingTimeMs", "createdAt")
                .isEqualTo(anExpectedCompletedVisionRecord());
        assertThat(persisted.getProcessingTimeMs()).isEqualTo(actualResponse.processingTimeMs());

        stubChatModel.stubError(new RuntimeException("Simulated outage for second record"));
        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(aValidWebpFile()))
                .andExpect(status().isOk());

        MvcResult historyResult = mockMvc.perform(get(HISTORY_URL)
                        .param("status", "COMPLETED")
                        .param("contentType", "image/png")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andReturn();

        List<AiAnalysisHistoryItem> historyItems = parsePagedContent(
                objectMapper,
                historyResult,
                AiAnalysisHistoryItem.class
        );
        assertThat(historyItems).hasSize(1);
        assertThat(historyItems.getFirst())
                .usingRecursiveComparison()
                .ignoringFields("id", "processingTimeMs", "createdAt")
                .isEqualTo(aVisionHistoryItem());
        assertThat(historyItems.getFirst().id()).isEqualTo(actualResponse.id());
        assertThat(parseTotalElements(objectMapper, historyResult)).isEqualTo(1L);
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("POST /analyze-document - should return 400 ProblemDetail for unsupported format and skip AI/DB")
    void givenUnsupportedFileFormat_analyzeDocument_shouldReturn400WithoutPersisting() throws Exception {
        MockMultipartFile pdfFile = anUnsupportedPdfFile();
        ProblemDetail expected = expectedBadRequestProblemDetail(
                "Unsupported file format 'application/pdf'. Allowed formats: image/png, image/jpeg, image/webp",
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(pdfFile))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        assertThat(stubChatModel.getCallCount()).isZero();
        assertThat(aiAnalysisRecordRepository.count()).isZero();
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("POST /analyze-document - should return 200 and persist FALLBACK record when ChatModel fails")
    void givenChatModelFailure_analyzeDocument_shouldReturn200AndPersistFallback() throws Exception {
        stubChatModel.stubError(new RuntimeException("Simulated Gemini outage"));
        MockMultipartFile webpFile = aValidWebpFile();
        DocumentAnalysisResult expected = aFallbackDocumentResult(
                "portfolio.webp",
                "image/webp",
                "AI document vision analysis failed (RuntimeException)."
        );

        MvcResult uploadResult = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(webpFile))
                .andExpect(status().isOk())
                .andReturn();

        DocumentAnalysisResult actual = parseResponse(objectMapper, uploadResult, DocumentAnalysisResult.class);
        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFields("id", "processingTimeMs", "createdAt")
                .isEqualTo(expected);
        assertThat(actual.analysis()).usingRecursiveComparison().isEqualTo(DocumentAnalysisPayload.createFallback());

        AiAnalysisRecord persisted = aiAnalysisRecordRepository.findById(actual.id()).orElseThrow();
        assertThat(persisted)
                .usingRecursiveComparison()
                .ignoringFields("id", "processingTimeMs", "createdAt")
                .isEqualTo(anExpectedFallbackVisionRecord(
                        "portfolio.webp",
                        "image/webp",
                        "AI document vision analysis failed (RuntimeException)."
                ));

        MvcResult historyResult = mockMvc.perform(get(HISTORY_URL)
                        .param("status", "FALLBACK"))
                .andExpect(status().isOk())
                .andReturn();

        List<AiAnalysisHistoryItem> fallbackHistory = parsePagedContent(
                objectMapper,
                historyResult,
                AiAnalysisHistoryItem.class
        );
        assertThat(fallbackHistory).hasSize(1);
        assertThat(fallbackHistory.getFirst().status()).isEqualTo(AiAnalysisStatus.FALLBACK);
        assertThat(fallbackHistory.getFirst().fileName()).isEqualTo("portfolio.webp");
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("POST /analyze-document (JPEG + applicationId) - should not override resume screening lookup")
    void givenJpegWithApplicationId_analyzeDocument_shouldPersistWithoutOverridingResumeScreening() throws Exception {
        stubChatModel.stubResponseJson(aValidVisionPayloadJson());

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(aValidJpegFile())
                        .param("applicationId", SAMPLE_APP_ID.toString())
                        .param("vacancyId", SAMPLE_VACANCY_ID.toString())
                        .param("context", "Diploma scan"))
                .andExpect(status().isOk())
                .andReturn();

        DocumentAnalysisResult actual = parseResponse(objectMapper, result, DocumentAnalysisResult.class);
        assertThat(actual.applicationId()).isEqualTo(SAMPLE_APP_ID);
        assertThat(actual.vacancyId()).isEqualTo(SAMPLE_VACANCY_ID);
        assertThat(actual.contentType()).isEqualTo("image/jpeg");

        mockMvc.perform(get("/api/v1/applications/" + SAMPLE_APP_ID + "/screening"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("POST /analyze-document - should return 400 ProblemDetail for file exceeding 10MB")
    void givenOversizedFile_analyzeDocument_shouldReturn400WithoutPersisting() throws Exception {
        ProblemDetail expected = expectedBadRequestProblemDetail(
                "File size exceeds 10MB limit",
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(anOversizedPngFile()))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        assertThat(stubChatModel.getCallCount()).isZero();
        assertThat(aiAnalysisRecordRepository.count()).isZero();
    }

    @Test
    @WithMockUser(username = "recruiter@candidai.ua", roles = "RECRUITER")
    @DisplayName("GET /history - should return 400 ProblemDetail when sort property is invalid")
    void givenInvalidSortProperty_getAnalysisHistory_shouldReturn400BadRequest() throws Exception {
        ProblemDetail expected = expectedBadRequestProblemDetail("placeholder", HISTORY_URL);

        MvcResult result = mockMvc.perform(get(HISTORY_URL)
                        .param("sort", "nonExistentField,desc"))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFields("detail", "properties.timestamp")
                .isEqualTo(expected);
        assertThat(actual.getDetail()).contains("nonExistentField");
    }

    @Test
    @DisplayName("POST /analyze-document & GET /history - should return 401 when unauthenticated")
    void givenUnauthenticatedRequest_accessVisionAndHistoryEndpoints_shouldReturn401Unauthorized() throws Exception {
        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(aValidPngFile()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(HISTORY_URL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "candidate@candidai.ua", roles = "CANDIDATE")
    @DisplayName("POST /analyze-document & GET /history - should forbid CANDIDATE role with 403")
    void givenCandidateRole_accessVisionAndHistoryEndpoints_shouldReturn403Forbidden() throws Exception {
        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(aValidPngFile()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(HISTORY_URL))
                .andExpect(status().isForbidden());
    }
}
