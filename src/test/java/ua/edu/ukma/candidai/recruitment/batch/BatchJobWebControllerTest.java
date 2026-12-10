package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;

@WebMvcTest(BatchJobWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class BatchJobWebControllerTest {

    private static final String BATCH_URL = "/admin/batch";
    private static final String EXPORT_URL = "/admin/batch/application-export";
    private static final long POSITIVE_EXECUTION_ID = 5L;
    private static final long LAUNCHED_EXECUTION_ID = 7L;
    private static final long MISSING_EXECUTION_ID = 999L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BatchJobService batchJobService;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/batch - should render dashboard without lookup when executionId omitted")
    void givenNoExecutionId_batchDashboard_shouldRenderWithoutLookup() throws Exception {
        mockMvc.perform(get(BATCH_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/batch"))
                .andExpect(model().attribute("statuses", ApplicationStatus.values()))
                .andExpect(model().attributeDoesNotExist("execution"));

        verifyNoInteractions(batchJobService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/batch?executionId=0 - should ignore non-positive executionId")
    void givenNonPositiveExecutionId_batchDashboard_shouldRenderWithoutLookup() throws Exception {
        mockMvc.perform(get(BATCH_URL).param("executionId", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/batch"))
                .andExpect(model().attributeDoesNotExist("execution"));

        verifyNoInteractions(batchJobService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/batch?executionId=5 - should lookup execution and render dashboard")
    void givenPositiveExecutionId_batchDashboard_shouldRenderWithExecutionLookup() throws Exception {
        BatchJobExecutionResponse response = aBatchJobExecutionResponse(POSITIVE_EXECUTION_ID);
        when(batchJobService.getExecution(POSITIVE_EXECUTION_ID)).thenReturn(response);

        mockMvc.perform(get(BATCH_URL).param("executionId", String.valueOf(POSITIVE_EXECUTION_ID)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/batch"))
                .andExpect(model().attribute("execution", response));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/batch?executionId=999 - should return 404 when execution missing")
    void givenMissingExecutionId_batchDashboard_shouldReturnNotFound() throws Exception {
        when(batchJobService.getExecution(MISSING_EXECUTION_ID))
                .thenThrow(new ResourceNotFoundException("Batch job execution not found: " + MISSING_EXECUTION_ID));

        mockMvc.perform(get(BATCH_URL).param("executionId", String.valueOf(MISSING_EXECUTION_ID)))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /admin/batch - should forbid non-ADMIN roles with 403")
    void givenRecruiterRole_batchDashboard_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(BATCH_URL))
                .andExpect(status().isForbidden());

        verifyNoInteractions(batchJobService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /admin/batch/application-export - should launch export job and redirect with flash")
    void givenAdminRole_launchExport_shouldLaunchAndRedirect() throws Exception {
        BatchJobExecutionResponse response = aBatchJobExecutionResponse(LAUNCHED_EXECUTION_ID);
        when(batchJobService.launchApplicationExport(ApplicationStatus.SCREENING)).thenReturn(response);

        mockMvc.perform(post(EXPORT_URL)
                        .param("status", ApplicationStatus.SCREENING.name())
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(BATCH_URL + "?executionId=" + LAUNCHED_EXECUTION_ID))
                .andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /admin/batch/application-export - job failure should redirect with errorMessage")
    void givenBatchFailure_launchExport_shouldRedirectWithErrorMessage() throws Exception {
        when(batchJobService.launchApplicationExport(any()))
                .thenThrow(new IllegalStateException("Job instance already running"));

        mockMvc.perform(post(EXPORT_URL).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(BATCH_URL))
                .andExpect(flash().attribute("errorMessage", "Job instance already running"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/batch/executions/{id}/download - should return CSV attachment")
    void givenValidExecution_downloadExport_shouldReturnCsvAttachment() throws Exception {
        ByteArrayResource csv = new ByteArrayResource("id,name\n1,Jane\n".getBytes());
        when(batchJobService.loadExportFile(POSITIVE_EXECUTION_ID))
                .thenReturn(new BatchJobService.ExportFile(csv, "applications-export.csv"));

        mockMvc.perform(get(BATCH_URL + "/executions/" + POSITIVE_EXECUTION_ID + "/download"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8"))
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        containsString("attachment; filename=\"applications-export.csv\"")
                ));
    }
}
