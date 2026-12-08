package ua.edu.ukma.candidai.interview.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import ua.edu.ukma.candidai.interview.dto.CancelInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.dto.RescheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.ScheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.model.InterviewType;
import ua.edu.ukma.candidai.interview.web.dto.CancelInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.InterviewListItemView;
import ua.edu.ukma.candidai.interview.web.dto.RescheduleInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.ScheduleInterviewForm;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.user.UserNotificationProfile;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.SEED_CANDIDATE_ID;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.SEED_COMPANY_ID;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.SEED_RECRUITER_ID;

public final class InterviewTestResources {

    public static final String INTERVIEWS_URL = "/interviews";
    public static final String RECRUITER_EMAIL = "author@candidai.ua";
    public static final String CANDIDATE_EMAIL = "candidate@candidai.ua";
    public static final String TECH_LEAD_EMAIL = "techlead@candidai.com";
    public static final String INTERVIEWER_NAME = "Test Author";
    public static final String CANDIDATE_NAME = "Test Candidate";
    public static final String MESSAGE_CODE_SCHEDULED = "interview.msg.scheduled";
    public static final String DEFAULT_SCHEDULED_MESSAGE = "Interview scheduled successfully!";

    public static final UUID VACANCY_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    public static final UUID APPLICATION_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    public static final UUID OTHER_APPLICATION_ID = UUID.fromString("20000000-0000-0000-0000-000000000002");
    public static final UUID INTERVIEW_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");
    public static final UUID OTHER_INTERVIEW_ID = UUID.fromString("30000000-0000-0000-0000-000000000002");

    public static final Instant DEFAULT_SCHEDULED_AT = Instant.parse("2028-05-15T12:00:00Z");
    public static final Instant OTHER_SCHEDULED_AT = Instant.parse("2028-05-16T12:00:00Z");
    public static final Instant EXPECTED_RESCHEDULED_AT = Instant.parse("2028-06-20T11:00:00Z");
    public static final Instant DEFAULT_TIMESTAMP = Instant.parse("2026-12-01T10:00:00Z");

    public static final LocalDateTime LOCAL_SCHEDULED_AT = LocalDateTime.of(2028, 5, 15, 15, 0);
    public static final LocalDateTime LOCAL_RESCHEDULE_AT = LocalDateTime.of(2028, 6, 20, 14, 0);

    public static final String FUTURE_SCHEDULED_AT_PARAM = "2028-05-15T15:00";
    public static final String RESCHEDULE_AT_PARAM = "2028-06-20T14:00";
    public static final String PAST_SCHEDULED_AT_PARAM = "2020-01-01T10:00";

    public static final String MEETING_LINK = "https://meet.google.com/abc-defg-hij";
    public static final String RESCHEDULE_MEETING_LINK = "https://meet.google.com/new-link";

    private InterviewTestResources() {
    }

    public static void insertVacancy(JdbcClient jdbcClient, UUID vacancyId) {
        jdbcClient.sql("""
                INSERT INTO vacancies (
                    id, company_id, author_id, assigned_recruiter_id,
                    title, category, seniority_level, description, status
                )
                VALUES (
                    :id, :companyId, :authorId, :authorId,
                    'Senior Java Developer', 'ENGINEERING', 'Senior', 'Backend development', 'OPEN'
                )
                """)
                .param("id", vacancyId)
                .param("companyId", SEED_COMPANY_ID)
                .param("authorId", SEED_RECRUITER_ID)
                .update();
    }

    public static void insertApplication(
            JdbcClient jdbcClient,
            UUID applicationId,
            UUID vacancyId,
            UUID candidateId,
            String candidateEmail,
            ApplicationStatus status) {
        jdbcClient.sql("""
                INSERT INTO applications (
                    id, vacancy_id, candidate_id, candidate_name, email, phone, resume_url, status
                )
                VALUES (
                    :id, :vacancyId, :candidateId, 'Test Candidate', :email, '+380501234567',
                    'https://storage.candidai.ukma.edu.ua/resumes/cv.pdf', :status
                )
                """)
                .param("id", applicationId)
                .param("vacancyId", vacancyId)
                .param("candidateId", candidateId)
                .param("email", candidateEmail)
                .param("status", status.name())
                .update();
    }

    public static void insertDefaultCandidateApplication(
            JdbcClient jdbcClient,
            UUID applicationId,
            UUID vacancyId,
            ApplicationStatus status) {
        insertApplication(jdbcClient, applicationId, vacancyId, SEED_CANDIDATE_ID, CANDIDATE_EMAIL, status);
    }

    public static void insertInterview(
            JdbcClient jdbcClient,
            UUID interviewId,
            UUID applicationId,
            UUID interviewerId,
            String interviewerName,
            InterviewStatus status,
            Instant scheduledAt) {
        jdbcClient.sql("""
                INSERT INTO interviews (
                    id, application_id, interviewer_id, interviewer_name,
                    type, status, scheduled_at, duration_minutes, meeting_link, notes, created_at, updated_at
                )
                VALUES (
                    :id, :applicationId, :interviewerId, :interviewerName,
                    'TECHNICAL', :status, :scheduledAt, 60, :meetingLink, 'System design', :createdAt, :updatedAt
                )
                """)
                .param("id", interviewId)
                .param("applicationId", applicationId)
                .param("interviewerId", interviewerId)
                .param("interviewerName", interviewerName)
                .param("status", status.name())
                .param("scheduledAt", OffsetDateTime.ofInstant(scheduledAt, ZoneOffset.UTC))
                .param("meetingLink", MEETING_LINK)
                .param("createdAt", OffsetDateTime.ofInstant(DEFAULT_TIMESTAMP, ZoneOffset.UTC))
                .param("updatedAt", OffsetDateTime.ofInstant(DEFAULT_TIMESTAMP, ZoneOffset.UTC))
                .update();
    }

    public static InterviewResponse expectedInterviewResponse(
            UUID interviewId,
            UUID applicationId,
            UUID interviewerId,
            String interviewerName,
            InterviewStatus status,
            Instant scheduledAt) {
        return new InterviewResponse(
                interviewId,
                applicationId,
                interviewerId,
                interviewerName,
                InterviewType.TECHNICAL,
                status,
                scheduledAt,
                60,
                MEETING_LINK,
                "System design",
                null,
                DEFAULT_TIMESTAMP,
                DEFAULT_TIMESTAMP
        );
    }

    public static UserNotificationProfile recruiterProfile() {
        return new UserNotificationProfile(SEED_RECRUITER_ID, INTERVIEWER_NAME, RECRUITER_EMAIL, null);
    }

    public static UserNotificationProfile candidateProfile() {
        return new UserNotificationProfile(SEED_CANDIDATE_ID, CANDIDATE_NAME, CANDIDATE_EMAIL, null);
    }

    public static ApplicationDetails applicationDetails() {
        return new ApplicationDetails(
                APPLICATION_ID,
                VACANCY_ID,
                CANDIDATE_NAME,
                CANDIDATE_EMAIL,
                "+380501234567",
                "https://storage.candidai.ukma.edu.ua/resumes/cv.pdf",
                ApplicationStatus.SCREENING,
                "Strong match"
        );
    }

    public static ApplicationDetails applicationDetailsWithoutEmail() {
        return new ApplicationDetails(
                APPLICATION_ID,
                VACANCY_ID,
                CANDIDATE_NAME,
                null,
                "+380501234567",
                "https://storage.candidai.ukma.edu.ua/resumes/cv.pdf",
                ApplicationStatus.INTERVIEW,
                null
        );
    }

    public static InterviewResponse scheduledInterviewResponse() {
        return expectedInterviewResponse(
                INTERVIEW_ID,
                APPLICATION_ID,
                SEED_RECRUITER_ID,
                INTERVIEWER_NAME,
                InterviewStatus.SCHEDULED,
                DEFAULT_SCHEDULED_AT
        );
    }

    public static InterviewResponse rescheduledInterviewResponse() {
        return expectedInterviewResponse(
                INTERVIEW_ID,
                APPLICATION_ID,
                SEED_RECRUITER_ID,
                INTERVIEWER_NAME,
                InterviewStatus.RESCHEDULED,
                EXPECTED_RESCHEDULED_AT
        );
    }

    public static InterviewResponse completedInterviewResponse() {
        return expectedInterviewResponse(
                OTHER_INTERVIEW_ID,
                APPLICATION_ID,
                SEED_RECRUITER_ID,
                INTERVIEWER_NAME,
                InterviewStatus.COMPLETED,
                OTHER_SCHEDULED_AT
        );
    }

    public static InterviewResponse cancelledInterviewResponse() {
        return new InterviewResponse(
                INTERVIEW_ID,
                APPLICATION_ID,
                SEED_RECRUITER_ID,
                INTERVIEWER_NAME,
                InterviewType.TECHNICAL,
                InterviewStatus.CANCELLED,
                DEFAULT_SCHEDULED_AT,
                60,
                MEETING_LINK,
                "System design",
                "Position closed",
                DEFAULT_TIMESTAMP,
                DEFAULT_TIMESTAMP
        );
    }

    public static InterviewListItemView scheduledInterviewListItemView() {
        return new InterviewListItemView(scheduledInterviewResponse(), CANDIDATE_NAME, CANDIDATE_EMAIL, true);
    }

    public static InterviewListItemView completedInterviewListItemView() {
        return new InterviewListItemView(completedInterviewResponse(), CANDIDATE_NAME, CANDIDATE_EMAIL, false);
    }

    public static InterviewListItemView fallbackInterviewListItemView() {
        return new InterviewListItemView(scheduledInterviewResponse(), APPLICATION_ID.toString(), "", true);
    }

    public static InterviewListItemView noEmailInterviewListItemView() {
        return new InterviewListItemView(scheduledInterviewResponse(), CANDIDATE_NAME, "", true);
    }

    public static ScheduleInterviewForm scheduleInterviewForm() {
        return new ScheduleInterviewForm(
                APPLICATION_ID,
                "  " + INTERVIEWER_NAME + "  ",
                InterviewType.TECHNICAL,
                LOCAL_SCHEDULED_AT,
                60,
                "  " + MEETING_LINK + "  ",
                "   "
        );
    }

    public static ScheduleInterviewRequest expectedScheduleInterviewRequest() {
        return new ScheduleInterviewRequest(
                APPLICATION_ID,
                SEED_RECRUITER_ID,
                INTERVIEWER_NAME,
                InterviewType.TECHNICAL,
                DEFAULT_SCHEDULED_AT,
                60,
                MEETING_LINK,
                null
        );
    }

    public static ScheduleInterviewRequest expectedScheduleInterviewRequestWithoutInterviewerId() {
        return new ScheduleInterviewRequest(
                APPLICATION_ID,
                null,
                INTERVIEWER_NAME,
                InterviewType.TECHNICAL,
                DEFAULT_SCHEDULED_AT,
                60,
                MEETING_LINK,
                null
        );
    }

    public static ScheduleInterviewForm expectedEmptyScheduleForm(String interviewerName) {
        return ScheduleInterviewForm.emptyForApplication(APPLICATION_ID, interviewerName);
    }

    public static RescheduleInterviewForm rescheduleInterviewForm() {
        return new RescheduleInterviewForm(
                LOCAL_RESCHEDULE_AT,
                90,
                "  " + RESCHEDULE_MEETING_LINK + "  ",
                "  Candidate asked to move  "
        );
    }

    public static RescheduleInterviewForm rescheduleInterviewFormWithBlankOptionalFields() {
        return new RescheduleInterviewForm(LOCAL_RESCHEDULE_AT, 60, "   ", "");
    }

    public static RescheduleInterviewRequest expectedRescheduleInterviewRequest() {
        return new RescheduleInterviewRequest(
                EXPECTED_RESCHEDULED_AT,
                90,
                RESCHEDULE_MEETING_LINK,
                "Candidate asked to move"
        );
    }

    public static RescheduleInterviewRequest expectedRescheduleInterviewRequestWithNullOptionalFields() {
        return new RescheduleInterviewRequest(EXPECTED_RESCHEDULED_AT, 60, null, null);
    }

    public static RescheduleInterviewForm expectedPrefilledRescheduleForm() {
        return new RescheduleInterviewForm(LOCAL_SCHEDULED_AT, 60, MEETING_LINK, "");
    }

    public static CancelInterviewForm cancelInterviewForm() {
        return new CancelInterviewForm("  Position closed  ");
    }

    public static CancelInterviewRequest expectedCancelInterviewRequest() {
        return new CancelInterviewRequest("Position closed");
    }
}
