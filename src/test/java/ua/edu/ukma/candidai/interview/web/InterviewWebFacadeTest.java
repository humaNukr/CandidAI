package ua.edu.ukma.candidai.interview.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.service.InterviewService;
import ua.edu.ukma.candidai.interview.web.dto.CancelInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.InterviewListItemView;
import ua.edu.ukma.candidai.interview.web.dto.RescheduleInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.ScheduleInterviewForm;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.user.UserApi;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.interview.web.InterviewTestResources.*;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.*;

@ExtendWith(MockitoExtension.class)
class InterviewWebFacadeTest {

    @Mock
    private InterviewService interviewService;

    @Mock
    private RecruitmentApi recruitmentApi;

    @Mock
    private UserApi userApi;

    @Mock
    private MessageSource messageSource;

    @Spy
    private InterviewWebMapper interviewWebMapper = Mappers.getMapper(InterviewWebMapper.class);

    @InjectMocks
    private InterviewWebFacade interviewWebFacade;

    @Test
    @DisplayName("getInterviews should filter by applicationId and enrich list items")
    void givenApplicationId_getInterviews_shouldFilterByApplicationAndEnrichViews() {
        List<InterviewListItemView> expected = List.of(
                completedInterviewListItemView(),
                scheduledInterviewListItemView()
        );

        when(interviewService.getInterviewsByApplicationId(APPLICATION_ID))
                .thenReturn(List.of(scheduledInterviewResponse(), completedInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetails());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(
                null, false, APPLICATION_ID, RECRUITER_EMAIL
        );

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterviews should combine mine and status filters")
    void givenMineAndStatusFilters_getInterviews_shouldFilterByBoth() {
        List<InterviewListItemView> expected = List.of(scheduledInterviewListItemView());

        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.of(recruiterProfile()));
        when(interviewService.getInterviewsByInterviewerId(SEED_RECRUITER_ID))
                .thenReturn(List.of(scheduledInterviewResponse(), completedInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetails());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(
                InterviewStatus.SCHEDULED, true, null, RECRUITER_EMAIL
        );

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterviews should filter by current interviewer when mine is true")
    void givenMineFilterAndKnownUser_getInterviews_shouldFilterByInterviewerId() {
        List<InterviewListItemView> expected = List.of(scheduledInterviewListItemView());

        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.of(recruiterProfile()));
        when(interviewService.getInterviewsByInterviewerId(SEED_RECRUITER_ID))
                .thenReturn(List.of(scheduledInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetails());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(
                InterviewStatus.SCHEDULED, true, null, RECRUITER_EMAIL
        );

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterviews should return empty list when mine is true and user profile is missing")
    void givenMineFilterAndUnknownUser_getInterviews_shouldReturnEmptyList() {
        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.empty());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(null, true, null, RECRUITER_EMAIL);

        assertThat(actual).isEmpty();
        verifyNoInteractions(interviewService);
    }

    @Test
    @DisplayName("getInterviews should filter by status when mine is false and status is provided")
    void givenStatusFilter_getInterviews_shouldFilterByStatus() {
        List<InterviewListItemView> expected = List.of(scheduledInterviewListItemView());

        when(interviewService.getInterviewsByStatus(InterviewStatus.SCHEDULED))
                .thenReturn(List.of(scheduledInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetails());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(
                InterviewStatus.SCHEDULED, false, null, RECRUITER_EMAIL
        );

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterviews should return all interviews when no filters are specified")
    void givenNoFilters_getInterviews_shouldReturnAllMappedViews() {
        List<InterviewListItemView> expected = List.of(noEmailInterviewListItemView());

        when(interviewService.getAllInterviews()).thenReturn(List.of(scheduledInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetailsWithoutEmail());

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(null, false, null, RECRUITER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterviews should fallback to applicationId and empty email when application is missing")
    void givenMissingApplication_getInterviews_shouldFallbackCandidateDetails() {
        List<InterviewListItemView> expected = List.of(fallbackInterviewListItemView());

        when(interviewService.getAllInterviews()).thenReturn(List.of(scheduledInterviewResponse()));
        when(recruitmentApi.getApplication(APPLICATION_ID))
                .thenThrow(new ResourceNotFoundException("Application not found"));

        List<InterviewListItemView> actual = interviewWebFacade.getInterviews(null, false, null, RECRUITER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getMyInterviews should return interviews for authenticated candidate")
    void givenCandidateEmail_getMyInterviews_shouldReturnCandidateInterviews() {
        List<InterviewResponse> expected = List.of(scheduledInterviewResponse());

        when(userApi.getUserNotificationProfileByEmail(CANDIDATE_EMAIL)).thenReturn(Optional.of(candidateProfile()));
        when(interviewService.getInterviewsForCandidate(SEED_CANDIDATE_ID))
                .thenReturn(List.of(scheduledInterviewResponse()));

        List<InterviewResponse> actual = interviewWebFacade.getMyInterviews(CANDIDATE_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getMyInterviews should return empty list when candidate email is blank")
    void givenBlankCandidateEmail_getMyInterviews_shouldReturnEmptyList() {
        List<InterviewResponse> actual = interviewWebFacade.getMyInterviews("   ");

        assertThat(actual).isEmpty();
        verifyNoInteractions(userApi, interviewService);
    }

    @Test
    @DisplayName("getApplicationContext should return application details from RecruitmentApi")
    void givenApplicationId_getApplicationContext_shouldReturnApplicationDetails() {
        ApplicationDetails expected = applicationDetails();

        when(recruitmentApi.getApplication(APPLICATION_ID)).thenReturn(applicationDetails());

        ApplicationDetails actual = interviewWebFacade.getApplicationContext(APPLICATION_ID);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("findApplicationContext should return null when application is not found")
    void givenMissingApplication_findApplicationContext_shouldReturnNull() {
        when(recruitmentApi.getApplication(APPLICATION_ID))
                .thenThrow(new ResourceNotFoundException("Application not found"));

        ApplicationDetails actual = interviewWebFacade.findApplicationContext(APPLICATION_ID);

        assertThat(actual).isNull();
    }

    @Test
    @DisplayName("buildScheduleForm should prefill interviewer name from user profile")
    void givenKnownUserEmail_buildScheduleForm_shouldPrefillInterviewerName() {
        ScheduleInterviewForm expected = expectedEmptyScheduleForm(INTERVIEWER_NAME);

        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.of(recruiterProfile()));

        ScheduleInterviewForm actual = interviewWebFacade.buildScheduleForm(APPLICATION_ID, RECRUITER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("buildScheduleForm should use empty interviewer name when user profile is missing")
    void givenUnknownUserEmail_buildScheduleForm_shouldUseEmptyInterviewerName() {
        ScheduleInterviewForm expected = expectedEmptyScheduleForm("");

        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.empty());

        ScheduleInterviewForm actual = interviewWebFacade.buildScheduleForm(APPLICATION_ID, RECRUITER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("schedule should map form with Kyiv timestamp, trimmed fields, and interviewerId")
    void givenScheduleFormAndKnownUser_schedule_shouldMapRequestAndDelegate() {
        ScheduleInterviewForm form = scheduleInterviewForm();
        InterviewResponse expected = scheduledInterviewResponse();

        when(userApi.getUserNotificationProfileByEmail(RECRUITER_EMAIL)).thenReturn(Optional.of(recruiterProfile()));
        when(interviewService.scheduleInterview(expectedScheduleInterviewRequest()))
                .thenReturn(scheduledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.schedule(form, RECRUITER_EMAIL);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("schedule should pass null interviewerId when user email is absent")
    void givenScheduleFormAndNullUser_schedule_shouldPassNullInterviewerId() {
        ScheduleInterviewForm form = scheduleInterviewForm();
        InterviewResponse expected = scheduledInterviewResponse();

        when(interviewService.scheduleInterview(expectedScheduleInterviewRequestWithoutInterviewerId()))
                .thenReturn(scheduledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.schedule(form, null);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getInterview should return interview from InterviewService")
    void givenInterviewId_getInterview_shouldReturnInterviewResponse() {
        InterviewResponse expected = scheduledInterviewResponse();

        when(interviewService.getInterviewById(INTERVIEW_ID)).thenReturn(scheduledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.getInterview(INTERVIEW_ID);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("buildRescheduleForm should convert scheduled timestamp to Kyiv local time")
    void givenInterviewResponse_buildRescheduleForm_shouldConvertTimestampToKyivTime() {
        InterviewResponse interview = scheduledInterviewResponse();
        RescheduleInterviewForm expected = expectedPrefilledRescheduleForm();

        RescheduleInterviewForm actual = interviewWebFacade.buildRescheduleForm(interview);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("reschedule should map form with Kyiv timestamp and trimmed optional fields")
    void givenRescheduleForm_reschedule_shouldMapRequestAndDelegate() {
        RescheduleInterviewForm form = rescheduleInterviewForm();
        InterviewResponse expected = rescheduledInterviewResponse();

        when(interviewService.rescheduleInterview(INTERVIEW_ID, expectedRescheduleInterviewRequest()))
                .thenReturn(rescheduledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.reschedule(INTERVIEW_ID, form);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("reschedule should convert blank optional fields to null")
    void givenBlankOptionalFields_reschedule_shouldConvertBlankFieldsToNull() {
        RescheduleInterviewForm form = rescheduleInterviewFormWithBlankOptionalFields();
        InterviewResponse expected = rescheduledInterviewResponse();

        when(interviewService.rescheduleInterview(
                INTERVIEW_ID, expectedRescheduleInterviewRequestWithNullOptionalFields()))
                .thenReturn(rescheduledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.reschedule(INTERVIEW_ID, form);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("cancel should trim reason via mapper and delegate to InterviewService")
    void givenCancelForm_cancel_shouldTrimReasonAndDelegate() {
        CancelInterviewForm form = cancelInterviewForm();
        InterviewResponse expected = cancelledInterviewResponse();

        when(interviewService.cancelInterview(INTERVIEW_ID, expectedCancelInterviewRequest()))
                .thenReturn(cancelledInterviewResponse());

        InterviewResponse actual = interviewWebFacade.cancel(INTERVIEW_ID, form);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("complete should delegate to InterviewService")
    void givenInterviewId_complete_shouldDelegateToService() {
        InterviewResponse expected = completedInterviewResponse();

        when(interviewService.completeInterview(OTHER_INTERVIEW_ID)).thenReturn(completedInterviewResponse());

        InterviewResponse actual = interviewWebFacade.complete(OTHER_INTERVIEW_ID);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("resolveMessage should resolve localized message via MessageSource")
    void givenCodeAndLocale_resolveMessage_shouldReturnLocalizedMessage() {
        when(messageSource.getMessage(MESSAGE_CODE_SCHEDULED, null, DEFAULT_SCHEDULED_MESSAGE, Locale.ENGLISH))
                .thenReturn(DEFAULT_SCHEDULED_MESSAGE);

        String actual = interviewWebFacade.resolveMessage(
                MESSAGE_CODE_SCHEDULED, DEFAULT_SCHEDULED_MESSAGE, Locale.ENGLISH
        );

        assertThat(actual).isEqualTo(DEFAULT_SCHEDULED_MESSAGE);
    }
}
