package ua.edu.ukma.candidai.interview.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.model.InterviewType;
import ua.edu.ukma.candidai.interview.web.dto.InterviewListItemView;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.interview.web.InterviewTestResources.*;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.*;

@IntegrationTest
class InterviewWebIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    @DisplayName("GET /interviews - should render all interviews for RECRUITER")
    void givenRecruiterRole_listInterviews_shouldRenderAllInterviews() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);
        insertInterview(jdbcClient, OTHER_INTERVIEW_ID, APPLICATION_ID, SEED_ADMIN_ID,
                "Test Admin", InterviewStatus.RESCHEDULED, OTHER_SCHEDULED_AT);

        MvcResult result = mockMvc.perform(get(INTERVIEWS_URL)
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/list"))
                .andExpect(model().attribute("statuses", InterviewStatus.values()))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<InterviewListItemView> items = (List<InterviewListItemView>) result.getModelAndView()
                .getModel().get("items");
        assertThat(items)
                .extracting(item -> item.interview().id())
                .containsExactly(OTHER_INTERVIEW_ID, INTERVIEW_ID);
    }

    @Test
    @DisplayName("GET /interviews?mine=true - should filter interviews by current interviewer")
    void givenMineFilter_listInterviews_shouldFilterByCurrentInterviewer() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);
        insertInterview(jdbcClient, OTHER_INTERVIEW_ID, APPLICATION_ID, SEED_ADMIN_ID,
                "Test Admin", InterviewStatus.SCHEDULED, OTHER_SCHEDULED_AT);

        MvcResult result = mockMvc.perform(get(INTERVIEWS_URL)
                        .param("mine", "true")
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/list"))
                .andExpect(model().attribute("mine", true))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<InterviewListItemView> items = (List<InterviewListItemView>) result.getModelAndView()
                .getModel().get("items");
        assertThat(items)
                .extracting(item -> item.interview().id())
                .containsExactly(INTERVIEW_ID);
    }

    @Test
    @DisplayName("GET /interviews - should return 403 Forbidden for CANDIDATE")
    void givenCandidateRole_listInterviews_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(INTERVIEWS_URL)
                        .with(user(CANDIDATE_EMAIL).roles("CANDIDATE")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /interviews - should redirect anonymous user to login")
    void givenAnonymousUser_listInterviews_shouldRedirectToLogin() throws Exception {
        mockMvc.perform(get(INTERVIEWS_URL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("GET /interviews/my - should render only current candidate interviews")
    void givenCandidateRole_listMyInterviews_shouldRenderCandidateInterviews() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertApplication(jdbcClient, OTHER_APPLICATION_ID, VACANCY_ID, SEED_ADMIN_ID,
                "other@candidai.ua", ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);
        insertInterview(jdbcClient, OTHER_INTERVIEW_ID, OTHER_APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, OTHER_SCHEDULED_AT);

        MvcResult result = mockMvc.perform(get(INTERVIEWS_URL + "/my")
                        .with(user(CANDIDATE_EMAIL).roles("CANDIDATE")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/my-list"))
                .andReturn();

        @SuppressWarnings("unchecked")
        List<InterviewResponse> interviews = (List<InterviewResponse>) result.getModelAndView()
                .getModel().get("interviews");
        assertThat(interviews)
                .usingRecursiveComparison()
                .isEqualTo(List.of(expectedInterviewResponse(
                        INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                        "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT
                )));
    }

    @Test
    @DisplayName("GET /interviews/my - should return 403 Forbidden for RECRUITER")
    void givenRecruiterRole_listMyInterviews_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(INTERVIEWS_URL + "/my")
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /interviews/new - should render schedule form with application context")
    void givenApplicationId_showScheduleForm_shouldRenderFormWithApplicationContext() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.SCREENING);

        mockMvc.perform(get(INTERVIEWS_URL + "/new")
                        .param("applicationId", APPLICATION_ID.toString())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/form"))
                .andExpect(model().attribute("types", InterviewType.values()))
                .andExpect(model().attributeExists("form", "candidateApp"));
    }

    @Test
    @DisplayName("POST /interviews - should persist interview and transition application to INTERVIEW")
    void givenValidForm_scheduleInterview_shouldPersistAndUpdateApplicationStatus() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.SCREENING);

        mockMvc.perform(post(INTERVIEWS_URL)
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("applicationId", APPLICATION_ID.toString())
                        .param("interviewerName", "Test Author")
                        .param("type", "TECHNICAL")
                        .param("scheduledAt", FUTURE_SCHEDULED_AT_PARAM)
                        .param("durationMinutes", "60")
                        .param("meetingLink", MEETING_LINK)
                        .param("notes", "Spring Boot live coding"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        String interviewStatus = jdbcClient.sql("SELECT status FROM interviews WHERE application_id = :appId")
                .param("appId", APPLICATION_ID)
                .query(String.class)
                .single();
        String applicationStatus = jdbcClient.sql("SELECT status FROM applications WHERE id = :appId")
                .param("appId", APPLICATION_ID)
                .query(String.class)
                .single();
        assertThat(interviewStatus).isEqualTo(InterviewStatus.SCHEDULED.name());
        assertThat(applicationStatus).isEqualTo(ApplicationStatus.INTERVIEW.name());
    }

    @Test
    @DisplayName("POST /interviews - should return form with validation errors and not insert row")
    void givenInvalidForm_scheduleInterview_shouldReturnFormWithErrorsAndNotPersist() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.SCREENING);

        mockMvc.perform(post(INTERVIEWS_URL)
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("applicationId", APPLICATION_ID.toString())
                        .param("interviewerName", "   ")
                        .param("type", "TECHNICAL")
                        .param("scheduledAt", PAST_SCHEDULED_AT_PARAM)
                        .param("durationMinutes", "60"))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/form"))
                .andExpect(model().attributeHasFieldErrors("form", "interviewerName", "scheduledAt"));

        Integer rowCount = jdbcClient.sql("SELECT COUNT(*) FROM interviews WHERE application_id = :appId")
                .param("appId", APPLICATION_ID)
                .query(Integer.class)
                .single();
        assertThat(rowCount).isZero();
    }

    @Test
    @DisplayName("POST /interviews - should redirect with error message when application is in APPLIED status")
    void givenAppliedApplication_scheduleInterview_shouldRedirectWithErrorAndNotPersist() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.APPLIED);

        mockMvc.perform(post(INTERVIEWS_URL)
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("applicationId", APPLICATION_ID.toString())
                        .param("interviewerName", "Test Author")
                        .param("type", "TECHNICAL")
                        .param("scheduledAt", FUTURE_SCHEDULED_AT_PARAM)
                        .param("durationMinutes", "60"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL + "/new?applicationId=" + APPLICATION_ID))
                .andExpect(flash().attributeExists("errorMessage"));

        Integer rowCount = jdbcClient.sql("SELECT COUNT(*) FROM interviews WHERE application_id = :appId")
                .param("appId", APPLICATION_ID)
                .query(Integer.class)
                .single();
        assertThat(rowCount).isZero();
    }

    @Test
    @DisplayName("GET /interviews/{id}/reschedule - should render reschedule form")
    void givenExistingInterview_showRescheduleForm_shouldRenderForm() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(get(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/reschedule")
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/reschedule-form"))
                .andExpect(model().attributeExists("interview", "form"));
    }

    @Test
    @DisplayName("POST /interviews/{id}/reschedule - should update scheduled_at and status in PostgreSQL")
    void givenValidForm_rescheduleInterview_shouldUpdateScheduledAtInPostgres() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(post(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/reschedule")
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD"))
                        .param("newScheduledAt", RESCHEDULE_AT_PARAM)
                        .param("durationMinutes", "90")
                        .param("meetingLink", RESCHEDULE_MEETING_LINK)
                        .param("reason", "Candidate asked to move"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        String status = jdbcClient.sql("SELECT status FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(String.class)
                .single();
        Instant scheduledAt = jdbcClient.sql("SELECT scheduled_at FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
        assertThat(status).isEqualTo(InterviewStatus.RESCHEDULED.name());
        assertThat(scheduledAt).isEqualTo(EXPECTED_RESCHEDULED_AT);
    }

    @Test
    @DisplayName("GET /interviews/{id}/cancel - should render cancel form")
    void givenExistingInterview_showCancelForm_shouldRenderForm() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(get(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/cancel")
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD")))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/cancel-form"))
                .andExpect(model().attributeExists("interview", "form"));
    }

    @Test
    @DisplayName("POST /interviews/{id}/cancel - should persist CANCELLED status and reason in PostgreSQL")
    void givenValidReason_cancelInterview_shouldUpdateStatusAndReasonInPostgres() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(post(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/cancel")
                        .with(csrf())
                        .with(user(RECRUITER_EMAIL).roles("RECRUITER"))
                        .param("reason", "Position closed"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        String status = jdbcClient.sql("SELECT status FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(String.class)
                .single();
        String reason = jdbcClient.sql("SELECT cancellation_reason FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(String.class)
                .single();
        assertThat(status).isEqualTo(InterviewStatus.CANCELLED.name());
        assertThat(reason).isEqualTo("Position closed");
    }

    @Test
    @DisplayName("POST /interviews/{id}/cancel - should reject blank reason and keep SCHEDULED status")
    void givenBlankReason_cancelInterview_shouldReturnValidationErrorAndKeepScheduledStatus() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(post(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/cancel")
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD"))
                        .param("reason", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("interviews/cancel-form"))
                .andExpect(model().attributeHasFieldErrors("form", "reason"));

        String status = jdbcClient.sql("SELECT status FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(String.class)
                .single();
        assertThat(status).isEqualTo(InterviewStatus.SCHEDULED.name());
    }

    @Test
    @DisplayName("POST /interviews/{id}/complete - should update status to COMPLETED in PostgreSQL")
    void givenScheduledInterview_completeInterview_shouldUpdateStatusToCompletedInPostgres() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.SCHEDULED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(post(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/complete")
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        String status = jdbcClient.sql("SELECT status FROM interviews WHERE id = :id")
                .param("id", INTERVIEW_ID)
                .query(String.class)
                .single();
        assertThat(status).isEqualTo(InterviewStatus.COMPLETED.name());
    }

    @Test
    @DisplayName("POST /interviews/{id}/complete - should redirect with error on already completed interview")
    void givenCompletedInterview_completeInterview_shouldRedirectWithErrorMessage() throws Exception {
        insertVacancy(jdbcClient, VACANCY_ID);
        insertDefaultCandidateApplication(jdbcClient, APPLICATION_ID, VACANCY_ID, ApplicationStatus.INTERVIEW);
        insertInterview(jdbcClient, INTERVIEW_ID, APPLICATION_ID, SEED_RECRUITER_ID,
                "Test Author", InterviewStatus.COMPLETED, DEFAULT_SCHEDULED_AT);

        mockMvc.perform(post(INTERVIEWS_URL + "/" + INTERVIEW_ID + "/complete")
                        .with(csrf())
                        .with(user(TECH_LEAD_EMAIL).roles("TECH_LEAD")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(INTERVIEWS_URL))
                .andExpect(flash().attribute("errorMessage", "Interview is already completed"));
    }
}
