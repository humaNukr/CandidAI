package ua.edu.ukma.candidai.assessment.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.*;

@WebMvcTest(AssessmentWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class AssessmentWebControllerTest {

    private static final String ASSESSMENTS_URL = "/assessments";
    private static final String ANALYZE_DOCUMENT_URL = "/assessments/analyze-document";
    private static final String RETRY_URL = "/assessments/applications/" + SAMPLE_APP_ID + "/retry";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssessmentService assessmentService;

    @MockitoBean
    private DocumentVisionAnalysisService documentVisionAnalysisService;

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /assessments - should render history view without status filter")
    void givenRecruiterRole_history_shouldRenderHistoryView() throws Exception {
        when(assessmentService.getAnalysisHistory(isNull(), isNull(), any()))
                .thenReturn(Page.empty());

        mockMvc.perform(get(ASSESSMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("assessments/history"))
                .andExpect(model().attributeExists("historyPage", "statuses"))
                // Cast null to Object so MockMvc matches the single-arg attribute(String, Object) overload.
                .andExpect(model().attribute("selectedStatus", (Object) null));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /assessments?status=COMPLETED - should pass selected status filter")
    void givenStatusFilter_history_shouldRenderFilteredHistoryView() throws Exception {
        when(assessmentService.getAnalysisHistory(eq(AiAnalysisStatus.COMPLETED), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(aVisionHistoryItem())));

        mockMvc.perform(get(ASSESSMENTS_URL).param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(view().name("assessments/history"))
                .andExpect(model().attribute("selectedStatus", AiAnalysisStatus.COMPLETED));
    }

    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("GET /assessments - should forbid CANDIDATE role with 403")
    void givenCandidateRole_history_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(ASSESSMENTS_URL))
                .andExpect(status().isForbidden());

        verifyNoInteractions(assessmentService);
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/analyze-document - valid PNG should analyze and redirect with successMessage")
    void givenValidPngFile_analyzeDocument_shouldAnalyzeAndRedirect() throws Exception {
        when(documentVisionAnalysisService.analyzeDocument(any(), isNull(), isNull(), isNull()))
                .thenReturn(aCompletedDocumentResult());

        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(aValidPngFile())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/analyze-document - empty file should fail @ValidImageFile without calling service")
    void givenEmptyFile_analyzeDocument_shouldRedirectWithValidationError() throws Exception {
        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(anEmptyPngFile())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                .andExpect(flash().attributeExists("errorMessage"));

        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/analyze-document - unsupported PDF should fail @ValidImageFile")
    void givenUnsupportedPdfFile_analyzeDocument_shouldRedirectWithValidationError() throws Exception {
        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(anUnsupportedPdfFile())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                // Verifies i18n message resolution for @ValidImageFile format failure.
                .andExpect(flash().attribute("errorMessage", UNSUPPORTED_PDF_ERROR));

        verifyNoInteractions(documentVisionAnalysisService);
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/analyze-document - IOException should be handled by @ExceptionHandler")
    void givenIoFailure_analyzeDocument_shouldRedirectWithErrorMessage() throws Exception {
        when(documentVisionAnalysisService.analyzeDocument(any(), isNull(), isNull(), isNull()))
                .thenThrow(new UncheckedIOException(new IOException("Stream closed")));

        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(aValidPngFile())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/analyze-document - MaxUploadSizeExceededException should flash size error")
    void givenOversizedMultipart_analyzeDocument_shouldRedirectWithErrorMessage() throws Exception {
        when(documentVisionAnalysisService.analyzeDocument(any(), isNull(), isNull(), isNull()))
                .thenThrow(new MaxUploadSizeExceededException(10_485_760L));

        mockMvc.perform(multipart(ANALYZE_DOCUMENT_URL)
                        .file(aValidPngFile())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                .andExpect(flash().attribute("errorMessage", FILE_TOO_LARGE_ERROR));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /assessments/applications/{id}/retry - valid ID should execute screening and redirect")
    void givenValidApplicationId_retryScreening_shouldExecuteAndRedirect() throws Exception {
        when(assessmentService.executeScreening(SAMPLE_APP_ID)).thenReturn(aCompletedScreeningResult());

        mockMvc.perform(post(RETRY_URL).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ASSESSMENTS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(assessmentService).executeScreening(SAMPLE_APP_ID);
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/applications/{id}/retry?redirectTo=application - redirects to application")
    void givenApplicationRedirect_retryScreening_shouldRedirectToApplicationDetail() throws Exception {
        when(assessmentService.executeScreening(SAMPLE_APP_ID)).thenReturn(aCompletedScreeningResult());

        mockMvc.perform(post(RETRY_URL).param("redirectTo", "application").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/applications/" + SAMPLE_APP_ID))
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /assessments/applications/{id}/retry - InvalidStateTransitionException flashes error")
    void givenHiredApplication_retryScreening_shouldFlashErrorAndRedirect() throws Exception {
        when(assessmentService.executeScreening(SAMPLE_APP_ID))
                .thenThrow(new InvalidStateTransitionException("Cannot run AI screening for hired application"));

        mockMvc.perform(post(RETRY_URL).param("redirectTo", "application").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/applications/" + SAMPLE_APP_ID))
                .andExpect(flash().attribute("errorMessage", "Cannot run AI screening for hired application"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /assessments/applications/{id}/retry - malformed UUID should return 404")
    void givenMalformedApplicationId_retryScreening_shouldReturnNotFound() throws Exception {
        // WebExceptionAdvice maps UUID MethodArgumentTypeMismatchException to the 404 error view.
        mockMvc.perform(post("/assessments/applications/not-a-uuid/retry").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));

        verifyNoInteractions(assessmentService);
    }
}
