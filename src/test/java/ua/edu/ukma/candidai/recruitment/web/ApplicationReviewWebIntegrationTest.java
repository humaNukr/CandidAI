package ua.edu.ukma.candidai.recruitment.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.recruitment.web.RecruitmentWebTestResources.*;

@IntegrationTest
class ApplicationReviewWebIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    private UUID vacancyId;
    private UUID applicationId;
    private String vacancyTitle;

    @BeforeEach
    void setUp() {
        vacancyId = UUID.randomUUID();
        applicationId = UUID.randomUUID();
        vacancyTitle = VACANCY_TITLE_PREFIX + vacancyId;
        // Seed raw vacancy via JdbcClient to isolate MVC review flows from vacancy creation endpoints
        insertVacancy(jdbcClient, vacancyId, vacancyTitle);
    }

    @Test
    @DisplayName("GET /applications/{id} - should render detail view with seeded data for RECRUITER")
    void givenRecruiterRole_viewApplicationDetail_shouldRenderDetailViewWithSeededData() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.INTERVIEW);

        MvcResult result = mockMvc.perform(get(detailUrl(applicationId))
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/detail"))
                .andExpect(model().attributeExists(
                        "app",
                        "vacancy",
                        "vacancyTitle",
                        "feedbacks",
                        "evaluation",
                        "candidateProfile",
                        "statuses",
                        "availableStatuses",
                        "decisions",
                        "statusForm",
                        "feedbackForm"
                ))
                .andExpect(model().attribute("vacancyTitle", vacancyTitle))
                .andExpect(model().attribute("canSubmitFeedback", true))
                .andExpect(model().attribute("canScheduleInterview", true))
                .andReturn();

        ApplicationResponse renderedApp = (ApplicationResponse) result.getModelAndView().getModel().get("app");
        assertThat(renderedApp)
                .usingRecursiveComparison()
                .ignoringFields("appliedAt", "updatedAt")
                .isEqualTo(expectedSeededApplicationResponse(applicationId, vacancyId, ApplicationStatus.INTERVIEW));
    }

    @Test
    @DisplayName("GET /applications/{id} - should render detail view for TECH_LEAD")
    void givenTechLeadRole_viewApplicationDetail_shouldRenderDetailView() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.INTERVIEW);

        mockMvc.perform(get(detailUrl(applicationId))
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD")))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/detail"))
                .andExpect(model().attribute("canSubmitFeedback", true));
    }

    @Test
    @DisplayName("GET /applications/{id} - should return 404 when application does not exist")
    void givenNonExistentApplication_viewApplicationDetail_shouldReturnNotFound() throws Exception {
        mockMvc.perform(get(detailUrl(UUID.randomUUID()))
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @DisplayName("GET /applications/{id} - should return 404 when id is malformed UUID")
    void givenMalformedId_viewApplicationDetail_shouldReturnNotFound() throws Exception {
        mockMvc.perform(get("/applications/not-a-uuid")
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @DisplayName("GET /applications/{id} - should forbid CANDIDATE role with 403")
    void givenCandidateRole_viewApplicationDetail_shouldReturnForbidden() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.APPLIED);

        mockMvc.perform(get(detailUrl(applicationId))
                        .with(user(CANDIDATE_EMAIL).roles("CANDIDATE")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /applications/{id} - should redirect anonymous user to login")
    void givenAnonymousUser_viewApplicationDetail_shouldRedirectToLogin() throws Exception {
        mockMvc.perform(get(detailUrl(applicationId)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("POST /applications/{id}/status - valid transition updates DB and flashes success")
    void givenValidTransition_updateStatus_shouldUpdateDatabaseAndFlashSuccess() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.APPLIED);

        mockMvc.perform(post(statusUrl(applicationId))
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("status", "SCREENING")
                        .param("comment", "Passed resume screening"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(detailUrl(applicationId)))
                .andExpect(flash().attributeExists("successMessage"));

        ApplicationStateSnapshot state = fetchApplicationState(jdbcClient, applicationId);
        assertThat(state)
                .usingRecursiveComparison()
                .isEqualTo(expectedApplicationState(ApplicationStatus.SCREENING, "Passed resume screening"));
    }

    @Test
    @DisplayName("POST /applications/{id}/status - REJECTED with blank comment returns validation error and keeps DB")
    void givenRejectedWithoutComment_updateStatus_shouldReturnValidationErrorAndNotUpdateDatabase() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.INTERVIEW);

        mockMvc.perform(post(statusUrl(applicationId))
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("status", "REJECTED")
                        .param("comment", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/detail"))
                .andExpect(model().attributeHasFieldErrors("statusForm", "comment"));

        ApplicationStateSnapshot state = fetchApplicationState(jdbcClient, applicationId);
        assertThat(state)
                .usingRecursiveComparison()
                .isEqualTo(expectedApplicationState(ApplicationStatus.INTERVIEW, INITIAL_COMMENT));
    }

    @Test
    @DisplayName("POST /applications/{id}/status - invalid transition flashes error and keeps DB unchanged")
    void givenInvalidTransition_updateStatus_shouldRedirectWithErrorAndKeepDatabaseUnchanged() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.APPLIED);

        mockMvc.perform(post(statusUrl(applicationId))
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("status", "OFFER")
                        .param("comment", "Jumping straight to offer"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(detailUrl(applicationId)))
                .andExpect(flash().attributeExists("errorMessage"));

        ApplicationStateSnapshot state = fetchApplicationState(jdbcClient, applicationId);
        assertThat(state)
                .usingRecursiveComparison()
                .isEqualTo(expectedApplicationState(ApplicationStatus.APPLIED, INITIAL_COMMENT));
    }

    @Test
    @DisplayName("POST /applications/{id}/feedbacks - valid payload persists feedback and resolves interviewerId")
    void givenValidFeedback_submitFeedback_shouldPersistRowWithResolvedInterviewerId() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.INTERVIEW);

        // Authenticate as seeded RECRUITER_EMAIL (with TECH_LEAD role) so UserApi resolves SEED_RECRUITER_ID
        mockMvc.perform(post(feedbackUrl(applicationId))
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("TECH_LEAD"))
                        .param("interviewerName", FEEDBACK_INTERVIEWER_NAME)
                        .param("technicalScore", "5")
                        .param("decision", "HIRE")
                        .param("notes", FEEDBACK_NOTES))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(detailUrl(applicationId)))
                .andExpect(flash().attributeExists("successMessage"));

        PersistedFeedbackSnapshot persisted = fetchPersistedFeedback(jdbcClient, applicationId);
        assertThat(persisted)
                .usingRecursiveComparison()
                .isEqualTo(expectedPersistedFeedback());
    }

    @Test
    @DisplayName("POST /applications/{id}/feedbacks - invalid payload returns form errors and does not insert row")
    void givenInvalidFeedback_submitFeedback_shouldReturnValidationErrorsAndNotPersist() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.INTERVIEW);

        mockMvc.perform(post(feedbackUrl(applicationId))
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD"))
                        .param("interviewerName", "")
                        .param("technicalScore", "6")
                        .param("decision", "HIRE")
                        .param("notes", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("applications/detail"))
                .andExpect(model().attributeHasFieldErrors(
                        "feedbackForm",
                        "interviewerName",
                        "technicalScore",
                        "notes"
                ));

        assertThat(countFeedbacksForApplication(jdbcClient, applicationId)).isZero();
    }

    @Test
    @DisplayName("POST /applications/{id}/feedbacks - non-INTERVIEW status flashes error and does not insert row")
    void givenNonInterviewApplication_submitFeedback_shouldRedirectWithErrorAndNotPersist() throws Exception {
        insertApplication(jdbcClient, applicationId, vacancyId, ApplicationStatus.APPLIED);

        mockMvc.perform(post(feedbackUrl(applicationId))
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD"))
                        .param("interviewerName", FEEDBACK_INTERVIEWER_NAME)
                        .param("technicalScore", "5")
                        .param("decision", "HIRE")
                        .param("notes", FEEDBACK_NOTES))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(detailUrl(applicationId)))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(countFeedbacksForApplication(jdbcClient, applicationId)).isZero();
    }
}
