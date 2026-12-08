package ua.edu.ukma.candidai.assessment.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisPayload;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.dto.ScreeningStatus;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;
import ua.edu.ukma.candidai.common.security.jwt.JwtValidatorService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AssessmentWebController.class)
class AssessmentWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssessmentService assessmentService;

    @MockitoBean
    private DocumentVisionAnalysisService documentVisionAnalysisService;

    @MockitoBean
    private JwtValidatorService jwtValidatorService;

    @Test
    @WithMockUser(roles = "RECRUITER")
    void history_shouldRenderHistoryView() throws Exception {
        when(assessmentService.getAnalysisHistory(any(), any(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/assessments"))
                .andExpect(status().isOk())
                .andExpect(view().name("assessments/history"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    void analyzeDocument_shouldAnalyzeImageAndRedirect() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "cv.png", "image/png", new byte[]{1, 2, 3});
        when(documentVisionAnalysisService.analyzeDocument(any(), any(), any(), any()))
                .thenReturn(new DocumentAnalysisResult(
                        UUID.randomUUID(), null, null, "cv.png", "image/png", AiAnalysisStatus.COMPLETED,
                        new DocumentAnalysisPayload(
                                "RESUME", 90, "Strong candidate", List.of("Java"), "HIRE", false),
                        null, 100L, Instant.now()));

        mockMvc.perform(multipart("/assessments/analyze-document").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/assessments"))
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void retryScreening_shouldExecuteAndRedirect() throws Exception {
        UUID appId = UUID.randomUUID();
        when(assessmentService.executeScreening(appId))
                .thenReturn(new AiScreeningResult(
                        appId, UUID.randomUUID(), ScreeningStatus.COMPLETED,
                        88, true, "Good match", List.of(), List.of(), List.of(), null, Instant.now()));

        mockMvc.perform(post("/assessments/applications/{id}/retry", appId).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/assessments"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(assessmentService).executeScreening(appId);
    }
}
