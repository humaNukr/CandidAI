package ua.edu.ukma.candidai.recruitment.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(ApplicationReviewWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class ApplicationReviewWebControllerResumeTest {

    private static final UUID APPLICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String RESUME_URL = "/applications/" + APPLICATION_ID + "/resume";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ApplicationReviewFacade reviewFacade;

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /applications/{id}/resume - should serve the stored resume inline for reviewers")
    void givenStoredResume_downloadResume_shouldServeInline() throws Exception {
        when(reviewFacade.loadResume(APPLICATION_ID)).thenReturn(new ApplicationReviewFacade.ResumeDownload(
                new ByteArrayResource("%PDF-1.4".getBytes()), MediaType.APPLICATION_PDF, "resume.pdf"));

        mockMvc.perform(get(RESUME_URL))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("inline")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("resume.pdf")));
    }

    @Test
    @WithMockUser(roles = "TECH_LEAD")
    @DisplayName("GET /applications/{id}/resume - should render the 404 page when the resume is missing")
    void givenMissingResume_downloadResume_shouldRender404() throws Exception {
        when(reviewFacade.loadResume(APPLICATION_ID)).thenThrow(new ResourceNotFoundException("no resume"));

        mockMvc.perform(get(RESUME_URL))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("GET /applications/{id}/resume - should forbid CANDIDATE with 403")
    void givenCandidateRole_downloadResume_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(RESUME_URL)).andExpect(status().isForbidden());
    }
}
