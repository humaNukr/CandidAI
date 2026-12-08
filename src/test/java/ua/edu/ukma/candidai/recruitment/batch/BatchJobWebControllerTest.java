package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.security.jwt.JwtValidatorService;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(BatchJobWebController.class)
class BatchJobWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BatchJobService batchJobService;

    @MockitoBean
    private JwtValidatorService jwtValidatorService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void batchDashboard_shouldRenderWithExecutionLookup() throws Exception {
        BatchJobExecutionResponse response = new BatchJobExecutionResponse(
                5L, "applicationExportJob", "COMPLETED", "COMPLETED",
                3L, 3L, 0L, "export.csv", LocalDateTime.now(), LocalDateTime.now());
        when(batchJobService.getExecution(5L)).thenReturn(response);

        mockMvc.perform(get("/admin/batch").param("executionId", "5"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/batch"))
                .andExpect(model().attributeExists("execution"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void launchExport_shouldLaunchAndRedirect() throws Exception {
        BatchJobExecutionResponse response = new BatchJobExecutionResponse(
                7L, "applicationExportJob", "COMPLETED", "COMPLETED",
                1L, 1L, 0L, "export.csv", LocalDateTime.now(), LocalDateTime.now());
        when(batchJobService.launchApplicationExport(any())).thenReturn(response);

        mockMvc.perform(post("/admin/batch/application-export").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/batch?executionId=7"))
                .andExpect(flash().attributeExists("successMessage"));
    }
}
