package ua.edu.ukma.candidai.assessment.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.*;

@WebMvcTest(AssessmentController.class)
@EnableSpringDataWebSupport
class AssessmentControllerTest {

    private static final int SAMPLE_SCREENING_SCORE = 88;
    private static final int PAGE_SIZE = 20;
    private static final String SCREENING_URL = "/api/v1/applications/" + SAMPLE_APP_ID + "/screening";
    private static final String ANALYZE_DOCUMENT_URL = "/api/v1/assessments/analyze-document";
    private static final String HISTORY_URL = "/api/v1/assessments/history";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AssessmentService assessmentService;

    @MockitoBean
    private DocumentVisionAnalysisService documentVisionAnalysisService;

    @Test
    @DisplayName("GET /api/v1/applications/{id}/screening - should return 200 Ok when screening result exists")
    void givenExistingScreening_getScreeningResult_shouldReturn200Ok() throws Exception {
        AiScreeningResult expected = AiScreeningResult.completed(
                SAMPLE_APP_ID, SAMPLE_VACANCY_ID, SAMPLE_SCREENING_SCORE, true, "Strong fit",
                List.of("Java"), List.of(), List.of("Q1"), Instant.parse("2026-09-21T10:00:00Z")
        );

        when(assessmentService.getScreeningResult(SAMPLE_APP_ID)).thenReturn(expected);

        MvcResult result = mockMvc.perform(get(SCREENING_URL))
                .andExpect(status().isOk())
                .andReturn();

        AiScreeningResult actual = parseResponse(objectMapper, result, AiScreeningResult.class);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("GET /api/v1/applications/{id}/screening - should return 404 ProblemDetail when result not found")
    void givenNonExistentId_getScreeningResult_shouldReturn404NotFound() throws Exception {
        String message = "Screening result not found for application: " + SAMPLE_APP_ID;
        ProblemDetail expected = expectedNotFoundProblemDetail(message, SCREENING_URL);

        when(assessmentService.getScreeningResult(SAMPLE_APP_ID))
                .thenThrow(new ResourceNotFoundException(message));

        MvcResult result = mockMvc.perform(get(SCREENING_URL))
                .andExpect(status().isNotFound())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
    }

    @Test
    @DisplayName("POST /api/v1/applications/{id}/screening - should trigger screening and return 200 Ok")
    void givenApplicationId_triggerScreening_shouldReturn200Ok() throws Exception {
        AiScreeningResult expected = AiScreeningResult.completed(
                SAMPLE_APP_ID, SAMPLE_VACANCY_ID, SAMPLE_SCREENING_SCORE, true, "Strong fit",
                List.of("Java"), List.of(), List.of("Q1"), Instant.parse("2026-09-21T10:00:00Z")
        );

        when(assessmentService.executeScreening(SAMPLE_APP_ID)).thenReturn(expected);

        MvcResult result = mockMvc.perform(post(SCREENING_URL))
                .andExpect(status().isOk())
                .andReturn();

        AiScreeningResult actual = parseResponse(objectMapper, result, AiScreeningResult.class);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("POST /api/v1/assessments/analyze-document - should analyze valid PNG image and return 200 Ok")
    void givenValidPngFile_analyzeDocument_shouldReturn200Ok() throws Exception {
        MockMultipartFile file = aValidPngFile();
        DocumentAnalysisResult expected = aCompletedDocumentResult();

        when(documentVisionAnalysisService.analyzeDocument(
                any(MultipartFile.class),
                isNull(),
                isNull(),
                isNull()
        )).thenReturn(expected);

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(file))
                .andExpect(status().isOk())
                .andReturn();

        DocumentAnalysisResult actual = parseResponse(objectMapper, result, DocumentAnalysisResult.class);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("POST /api/v1/assessments/analyze-document - should return 400 ProblemDetail for empty file")
    void givenEmptyFile_analyzeDocument_shouldReturn400BadRequest() throws Exception {
        MockMultipartFile emptyFile = anEmptyPngFile();
        ProblemDetail expected = expectedValidationProblemDetail(
                Map.of("file", "Неможливо проаналізувати порожній файл"),
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(emptyFile))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @DisplayName("POST /api/v1/assessments/analyze-document - should localize validation message for lang=en")
    void givenEnglishLangParamAndEmptyFile_analyzeDocument_shouldReturnEnglish400BadRequest() throws Exception {
        MockMultipartFile emptyFile = anEmptyPngFile();
        ProblemDetail expected = expectedValidationProblemDetail(
                Map.of("file", "Cannot analyze empty file"),
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(emptyFile)
                        .param("lang", "en"))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @DisplayName("POST /api/v1/assessments/analyze-document - should return 400 ProblemDetail for unsupported MIME")
    void givenUnsupportedFileType_analyzeDocument_shouldReturn400BadRequest() throws Exception {
        MockMultipartFile pdfFile = anUnsupportedPdfFile();
        ProblemDetail expected = expectedValidationProblemDetail(
                Map.of("file", UNSUPPORTED_PDF_ERROR),
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(pdfFile))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @DisplayName("POST /api/v1/assessments/analyze-document - should return 400 ProblemDetail for spoofed content")
    void givenSpoofedImageFile_analyzeDocument_shouldReturn400BadRequest() throws Exception {
        MockMultipartFile spoofedFile = aSpoofedJpegAsPngFile();
        ProblemDetail expected = expectedValidationProblemDetail(
                Map.of("file", CONTENT_MISMATCH_ERROR),
                ANALYZE_DOCUMENT_URL
        );

        MvcResult result = mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL).file(spoofedFile))
                .andExpect(status().isBadRequest())
                .andReturn();

        ProblemDetail actual = parseProblemDetail(objectMapper, result);
        assertThat(actual).usingRecursiveComparison().ignoringFields("properties.timestamp").isEqualTo(expected);
        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @DisplayName("GET /api/v1/assessments/history - should delegate filters and pageable and return 200 Ok")
    void givenHistoryFilters_getAnalysisHistory_shouldReturnPagedItems() throws Exception {
        AiAnalysisHistoryItem expectedItem = aVisionHistoryItem();
        Pageable expectedPageable = PageRequest.of(0, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"));

        when(assessmentService.getAnalysisHistory(
                AiAnalysisStatus.COMPLETED,
                " IMAGE/PNG ",
                expectedPageable
        )).thenReturn(new PageImpl<>(List.of(expectedItem), expectedPageable, 1));

        MvcResult result = mockMvc.perform(get(HISTORY_URL)
                        .param("status", "COMPLETED")
                        .param("contentType", " IMAGE/PNG "))
                .andExpect(status().isOk())
                .andReturn();

        List<AiAnalysisHistoryItem> actualContent = parsePagedContent(
                objectMapper,
                result,
                AiAnalysisHistoryItem.class
        );
        assertThat(actualContent).usingRecursiveComparison().isEqualTo(List.of(expectedItem));
        assertThat(parseTotalElements(objectMapper, result)).isEqualTo(1L);
    }
}
