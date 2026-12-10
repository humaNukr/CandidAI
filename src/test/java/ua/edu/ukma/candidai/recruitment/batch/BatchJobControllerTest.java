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
import ua.edu.ukma.candidai.common.exception.GlobalExceptionHandler;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BatchJobController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, GlobalExceptionHandler.class})
class BatchJobControllerTest {

    private static final String DOWNLOAD_URL = "/api/v1/batch/jobs/executions/5/download";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BatchJobService batchJobService;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /executions/{id}/download - should stream the CSV as an attachment")
    void givenExistingExport_downloadExport_shouldReturnCsvAttachment() throws Exception {
        when(batchJobService.loadExportFile(5L)).thenReturn(new BatchJobService.ExportFile(
                new ByteArrayResource("id,name\n1,Jane".getBytes()), "applications-export-5.csv"));

        mockMvc.perform(get(DOWNLOAD_URL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("applications-export-5.csv")))
                .andExpect(content().string("id,name\n1,Jane"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /executions/{id}/download - should return 404 when the export file is missing")
    void givenMissingExport_downloadExport_shouldReturnNotFound() throws Exception {
        when(batchJobService.loadExportFile(5L)).thenThrow(new ResourceNotFoundException("missing"));

        mockMvc.perform(get(DOWNLOAD_URL)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("GET /executions/{id}/download - should forbid CANDIDATE with 403")
    void givenCandidateRole_downloadExport_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(DOWNLOAD_URL)).andExpect(status().isForbidden());
    }
}
