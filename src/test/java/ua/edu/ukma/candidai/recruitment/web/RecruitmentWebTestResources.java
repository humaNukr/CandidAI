package ua.edu.ukma.candidai.recruitment.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import ua.edu.ukma.candidai.common.assessment.ScreeningReportView;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.model.InterviewDecision;
import ua.edu.ukma.candidai.recruitment.dto.request.SubmitInterviewFeedbackRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;
import ua.edu.ukma.candidai.recruitment.service.strategy.EvaluationResult;
import ua.edu.ukma.candidai.recruitment.web.dto.SubmitInterviewFeedbackForm;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.util.List;
import java.util.UUID;

import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.*;

public final class RecruitmentWebTestResources {

    public static final String REVIEWER_EMAIL = "lead@candidai.ua";
    public static final String REVIEWER_NAME = "Alex Lead";
    public static final String RECRUITER_EMAIL = "author@candidai.ua";
    public static final String TECH_LEAD_EMAIL = "techlead@candidai.com";
    public static final String CANDIDATE_EMAIL = "candidate@candidai.ua";

    public static final String VACANCY_TITLE_PREFIX = "Senior Java Engineer ";
    public static final String SEEDED_CANDIDATE_NAME = "Taras Shevchenko";
    public static final String SEEDED_CANDIDATE_PHONE = "+380501234567";
    public static final String SEEDED_RESUME_URL = "https://storage.candidai.ukma.edu.ua/resumes/taras_cv.pdf";
    public static final String INITIAL_COMMENT = "Initial note";
    public static final int SEEDED_MATCHING_SCORE = 88;
    public static final String FEEDBACK_INTERVIEWER_NAME = "Test Author";
    public static final String FEEDBACK_NOTES = "Strong system design and Java skills";

    private RecruitmentWebTestResources() {
    }

    public static String detailUrl(UUID applicationId) {
        return "/applications/" + applicationId;
    }

    public static String statusUrl(UUID applicationId) {
        return detailUrl(applicationId) + "/status";
    }

    public static String feedbackUrl(UUID applicationId) {
        return detailUrl(applicationId) + "/feedbacks";
    }

    public static void insertVacancy(JdbcClient jdbcClient, UUID vacancyId, String title) {
        jdbcClient.sql("""
                INSERT INTO vacancies (id, company_id, author_id, title, category, seniority_level, description, status)
                VALUES (:id, :companyId, :authorId, :title, 'ENGINEERING', 'Senior', 'Backend development', 'OPEN')
                """)
                .param("id", vacancyId)
                .param("companyId", SEED_COMPANY_ID)
                .param("authorId", SEED_RECRUITER_ID)
                .param("title", title)
                .update();
    }

    public static void insertApplication(
            JdbcClient jdbcClient,
            UUID applicationId,
            UUID vacancyId,
            ApplicationStatus status) {
        jdbcClient.sql("""
                INSERT INTO applications (
                    id, vacancy_id, candidate_id, candidate_name, email, phone,
                    resume_url, status, matching_score, comment
                )
                VALUES (
                    :id, :vacancyId, :candidateId, :candidateName, :email, :phone,
                    :resumeUrl, :status, :matchingScore, :comment
                )
                """)
                .param("id", applicationId)
                .param("vacancyId", vacancyId)
                .param("candidateId", SEED_CANDIDATE_ID)
                .param("candidateName", SEEDED_CANDIDATE_NAME)
                .param("email", CANDIDATE_EMAIL)
                .param("phone", SEEDED_CANDIDATE_PHONE)
                .param("resumeUrl", SEEDED_RESUME_URL)
                .param("status", status.name())
                .param("matchingScore", SEEDED_MATCHING_SCORE)
                .param("comment", INITIAL_COMMENT)
                .update();
    }

    public static ApplicationStateSnapshot fetchApplicationState(JdbcClient jdbcClient, UUID applicationId) {
        return jdbcClient.sql("SELECT status, comment FROM applications WHERE id = :id")
                .param("id", applicationId)
                .query(ApplicationStateSnapshot.class)
                .single();
    }

    public static PersistedFeedbackSnapshot fetchPersistedFeedback(JdbcClient jdbcClient, UUID applicationId) {
        return jdbcClient.sql("""
                SELECT interviewer_id, interviewer_name, technical_score, decision, notes
                FROM interview_feedbacks
                WHERE application_id = :applicationId
                """)
                .param("applicationId", applicationId)
                .query(PersistedFeedbackSnapshot.class)
                .single();
    }

    public static Integer countFeedbacksForApplication(JdbcClient jdbcClient, UUID applicationId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM interview_feedbacks WHERE application_id = :applicationId")
                .param("applicationId", applicationId)
                .query(Integer.class)
                .single();
    }

    public static ApplicationResponse expectedSeededApplicationResponse(
            UUID applicationId,
            UUID vacancyId,
            ApplicationStatus status) {
        return new ApplicationResponse(
                applicationId,
                vacancyId,
                SEED_CANDIDATE_ID,
                SEEDED_CANDIDATE_NAME,
                CANDIDATE_EMAIL,
                SEEDED_CANDIDATE_PHONE,
                SEEDED_RESUME_URL,
                status,
                SEEDED_MATCHING_SCORE,
                INITIAL_COMMENT,
                null,
                null
        );
    }

    public static ApplicationStateSnapshot expectedApplicationState(ApplicationStatus status, String comment) {
        return new ApplicationStateSnapshot(status.name(), comment);
    }

    public static PersistedFeedbackSnapshot expectedPersistedFeedback() {
        return new PersistedFeedbackSnapshot(
                SEED_RECRUITER_ID,
                FEEDBACK_INTERVIEWER_NAME,
                5,
                InterviewDecision.HIRE.name(),
                FEEDBACK_NOTES
        );
    }

    public static VacancyDetails aVacancyDetails() {
        return new VacancyDetails(
                DEFAULT_VACANCY_ID,
                "Senior Java Engineer",
                "Backend development",
                List.of("Java", "Spring Boot"),
                List.of("Docker"),
                "Senior"
        );
    }

    public static UserNotificationProfile aCandidateProfile() {
        return new UserNotificationProfile(
                DEFAULT_CANDIDATE_ID,
                DEFAULT_CANDIDATE_NAME,
                DEFAULT_EMAIL,
                null
        );
    }

    public static UserNotificationProfile aReviewerProfile() {
        return new UserNotificationProfile(
                DEFAULT_FEEDBACK_ID,
                REVIEWER_NAME,
                REVIEWER_EMAIL,
                null
        );
    }

    public static ApplicationReviewView anApplicationReviewView(
            ApplicationResponse app,
            VacancyDetails vacancy,
            ScreeningReportView screeningReport,
            List<InterviewFeedbackResponse> feedbacks,
            EvaluationResult evaluation,
            UserNotificationProfile candidateProfile,
            List<ApplicationStatus> availableStatuses,
            ApplicationStatus defaultTargetStatus,
            String defaultInterviewerName) {
        // Mirror ApplicationReviewMapper defaults and status-gating flags for recursive view assertions
        return new ApplicationReviewView(
                app,
                vacancy,
                vacancy != null ? vacancy.title() : "Вакансія",
                ApplyWebFacade.resolveResumeHref(app),
                screeningReport,
                feedbacks,
                evaluation,
                candidateProfile,
                List.of(ApplicationStatus.values()),
                availableStatuses,
                List.of(InterviewDecision.values()),
                app.status() == ApplicationStatus.INTERVIEW,
                app.status() == ApplicationStatus.SCREENING || app.status() == ApplicationStatus.INTERVIEW,
                app.status() != ApplicationStatus.HIRED,
                UpdateApplicationStatusForm.forStatus(defaultTargetStatus),
                SubmitInterviewFeedbackForm.withInterviewer(defaultInterviewerName)
        );
    }

    public static UpdateApplicationStatusForm aStatusForm(ApplicationStatus status, String comment) {
        return new UpdateApplicationStatusForm(status, comment);
    }

    public static SubmitInterviewFeedbackForm aFeedbackForm() {
        // Deliberately pad whitespace to verify ApplicationReviewMapper#trimToNull normalization
        return new SubmitInterviewFeedbackForm(
                "  " + REVIEWER_NAME + "  ",
                4,
                "  Strong skills  ",
                InterviewDecision.HIRE
        );
    }

    public static SubmitInterviewFeedbackRequest aSubmittedFeedbackRequest() {
        return new SubmitInterviewFeedbackRequest(
                REVIEWER_NAME,
                4,
                "Strong skills",
                InterviewDecision.HIRE
        );
    }

    public record ApplicationStateSnapshot(String status, String comment) {
    }

    public record PersistedFeedbackSnapshot(
            UUID interviewerId,
            String interviewerName,
            Integer technicalScore,
            String decision,
            String notes
    ) {
    }
}
