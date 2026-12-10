package ua.edu.ukma.candidai.recruitment.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;
import ua.edu.ukma.candidai.common.storage.FileStorageService;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.service.ApplicationService;
import ua.edu.ukma.candidai.user.UserApi;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = CandidateApplicationsWebController.class)
@Import({
        MethodSecurityConfiguration.class,
        TestSecurityConfiguration.class,
        WebExceptionAdvice.class,
        ApplyWebFacade.class
})
class CandidateApplicationsWebControllerTest {

    private static final UUID VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID CANDIDATE_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final String MY_APPLICATIONS_URL = "/applications/my";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ApplicationService applicationService;

    @MockitoBean
    private FileStorageService fileStorageService;

    @MockitoBean
    private UserApi userApi;

    @MockitoBean
    private VacancyApi vacancyApi;

    @Test
    @DisplayName("GET /applications/my - should return candidate's applications view")
    @WithMockUser(username = "candidate@candidai.com", roles = "CANDIDATE")
    void givenCandidateRole_listMyApplications_shouldReturnOkWithApplications() throws Exception {
        ApplicationResponse app = new ApplicationResponse(
                UUID.randomUUID(), VACANCY_ID, CANDIDATE_ID, "Jane Doe", "candidate@candidai.com",
                "+380501234567", ApplyWebFacade.STORAGE_URL_PREFIX + "cv.pdf",
                ApplicationStatus.APPLIED, 88, "Strong Java", Instant.now(), Instant.now()
        );
        when(userApi.getUserNotificationProfileByEmail("candidate@candidai.com")).thenReturn(
                Optional.of(new UserNotificationProfile(CANDIDATE_ID, "Jane Doe", "candidate@candidai.com", null))
        );
        when(applicationService.getApplicationsByCandidate(CANDIDATE_ID)).thenReturn(List.of(app));
        when(vacancyApi.getVacancyDetails(VACANCY_ID)).thenReturn(
                new VacancyDetails(VACANCY_ID, "Java Developer", "Desc", List.of("Java"), List.of(), "Senior")
        );
        when(vacancyApi.isVacancyOpen(VACANCY_ID)).thenReturn(true);

        MvcResult result = mockMvc.perform(get(MY_APPLICATIONS_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/my-list"))
                .andExpect(model().attributeExists("applications"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .contains("Java Developer")
                .contains("/vacancies/" + VACANCY_ID + "/apply");
    }

    @Test
    @DisplayName("GET /applications/my - should render empty state when candidate has no applications")
    @WithMockUser(username = "candidate@candidai.com", roles = "CANDIDATE")
    void givenNoApplications_listMyApplications_shouldRenderEmptyState() throws Exception {
        when(userApi.getUserNotificationProfileByEmail("candidate@candidai.com")).thenReturn(
                Optional.of(new UserNotificationProfile(CANDIDATE_ID, "Jane Doe", "candidate@candidai.com", null))
        );
        when(applicationService.getApplicationsByCandidate(CANDIDATE_ID)).thenReturn(List.of());

        mockMvc.perform(get(MY_APPLICATIONS_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/my-list"))
                .andExpect(model().attribute("applications", List.of()));
    }

    @Test
    @DisplayName("GET /applications/my - should reject non-candidate roles with 403 Forbidden")
    @WithMockUser(username = "recruiter@candidai.com", roles = "RECRUITER")
    void givenRecruiterRole_listMyApplications_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(MY_APPLICATIONS_URL))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /applications/my - should reject anonymous user")
    @WithAnonymousUser
    void givenAnonymousUser_listMyApplications_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(MY_APPLICATIONS_URL))
                .andExpect(status().isForbidden());
    }
}
