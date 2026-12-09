package ua.edu.ukma.candidai.interview.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.interview.dto.CancelInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.dto.RescheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.ScheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.event.InterviewCancelledEvent;
import ua.edu.ukma.candidai.interview.event.InterviewCompletedEvent;
import ua.edu.ukma.candidai.interview.event.InterviewRescheduledEvent;
import ua.edu.ukma.candidai.interview.event.InterviewScheduledEvent;
import ua.edu.ukma.candidai.interview.model.Interview;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.model.InterviewType;
import ua.edu.ukma.candidai.interview.repository.InterviewRepository;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceImplTest {

    @Mock
    private InterviewRepository interviewRepository;

    @Mock
    private RecruitmentApi recruitmentApi;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Spy
    private CommonGenerator commonGenerator = new CommonGenerator();

    @InjectMocks
    private InterviewServiceImpl interviewService;

    private UUID applicationId;
    private UUID interviewId;
    private UUID interviewerId;
    private UUID candidateId;
    private UUID vacancyId;
    private Instant scheduledTime;

    @BeforeEach
    void setUp() {
        applicationId = UUID.randomUUID();
        interviewId = UUID.randomUUID();
        interviewerId = UUID.randomUUID();
        candidateId = UUID.randomUUID();
        vacancyId = UUID.randomUUID();
        scheduledTime = Instant.now().plus(2, ChronoUnit.DAYS);
    }

    @Test
    @DisplayName("scheduleInterview should save interview, update application status and publish event")
    void givenValidRequest_scheduleInterview_shouldSaveAndUpdateStatusAndPublishEvent() {
        ScheduleInterviewRequest request = new ScheduleInterviewRequest(
                applicationId,
                interviewerId,
                "John Interviewer",
                InterviewType.TECHNICAL,
                scheduledTime,
                45,
                "https://meet.google.com/xyz",
                "Coding challenge"
        );
        ApplicationDetails appDetails = new ApplicationDetails(
                applicationId, vacancyId, "Alice Candidate",
                "alice@example.com", "+380501112233", "resume.pdf",
                ApplicationStatus.SCREENING, "Good match"
        );

        when(recruitmentApi.getApplication(applicationId)).thenReturn(appDetails);
        when(interviewRepository.save(any(Interview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterviewResponse response = interviewService.scheduleInterview(request);

        assertThat(response.applicationId()).isEqualTo(applicationId);
        assertThat(response.interviewerName()).isEqualTo("John Interviewer");
        assertThat(response.type()).isEqualTo(InterviewType.TECHNICAL);
        assertThat(response.status()).isEqualTo(InterviewStatus.SCHEDULED);
        assertThat(response.durationMinutes()).isEqualTo(45);
        verify(recruitmentApi).updateStatus(eq(applicationId), eq(ApplicationStatus.INTERVIEW), any());
        verify(interviewRepository).save(any(Interview.class));

        ArgumentCaptor<InterviewScheduledEvent> eventCaptor = ArgumentCaptor.forClass(InterviewScheduledEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().applicationId()).isEqualTo(applicationId);
        assertThat(eventCaptor.getValue().interviewerName()).isEqualTo("John Interviewer");
    }

    @Test
    @DisplayName("scheduleInterview should throw InvalidStateTransitionException when application in APPLIED status")
    void givenAppliedApplication_scheduleInterview_shouldThrowInvalidStateTransitionException() {
        ScheduleInterviewRequest request = new ScheduleInterviewRequest(
                applicationId, interviewerId, "John", InterviewType.HR_SCREENING,
                scheduledTime, 30, null, null
        );
        ApplicationDetails appDetails = new ApplicationDetails(
                applicationId, vacancyId, "Alice Candidate",
                "alice@example.com", "+380501112233", "resume.pdf",
                ApplicationStatus.APPLIED, "Good match"
        );

        when(recruitmentApi.getApplication(applicationId)).thenReturn(appDetails);

        assertThatThrownBy(() -> interviewService.scheduleInterview(request))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("Cannot schedule interview for application in APPLIED status");

        verify(interviewRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("scheduleInterview should throw InvalidStateTransitionException when application in terminal status")
    void givenTerminalApplication_scheduleInterview_shouldThrowInvalidStateTransitionException() {
        ScheduleInterviewRequest request = new ScheduleInterviewRequest(
                applicationId, interviewerId, "John", InterviewType.HR_SCREENING,
                scheduledTime, 30, null, null
        );
        ApplicationDetails appDetails = new ApplicationDetails(
                applicationId, vacancyId, "Alice Candidate",
                "alice@example.com", "+380501112233", "resume.pdf",
                ApplicationStatus.REJECTED, "Rejected"
        );

        when(recruitmentApi.getApplication(applicationId)).thenReturn(appDetails);

        assertThatThrownBy(() -> interviewService.scheduleInterview(request))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("Cannot schedule interview for application in terminal status");

        verify(interviewRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("scheduleInterview should succeed without status update when application already in INTERVIEW status")
    void givenInterviewStatusApplication_scheduleInterview_shouldScheduleWithoutStatusUpdate() {
        ScheduleInterviewRequest request = new ScheduleInterviewRequest(
                applicationId, interviewerId, "John", InterviewType.TECHNICAL,
                scheduledTime, 60, null, null
        );
        ApplicationDetails appDetails = new ApplicationDetails(
                applicationId, vacancyId, "Alice Candidate",
                "alice@example.com", "+380501112233", "resume.pdf",
                ApplicationStatus.INTERVIEW, "In interview"
        );

        when(recruitmentApi.getApplication(applicationId)).thenReturn(appDetails);
        when(interviewRepository.save(any(Interview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterviewResponse response = interviewService.scheduleInterview(request);

        assertThat(response.status()).isEqualTo(InterviewStatus.SCHEDULED);
        verify(recruitmentApi, never()).updateStatus(any(), any(), any());
        verify(interviewRepository).save(any(Interview.class));
        verify(eventPublisher).publishEvent(any(InterviewScheduledEvent.class));
    }

    @Test
    @DisplayName("scheduleInterview should throw ResourceNotFoundException when application does not exist")
    void givenNonExistentApplication_scheduleInterview_shouldThrowException() {
        ScheduleInterviewRequest request = new ScheduleInterviewRequest(
                applicationId, interviewerId, "John", InterviewType.HR_SCREENING,
                scheduledTime, 30, null, null
        );

        when(recruitmentApi.getApplication(applicationId))
                .thenThrow(new ResourceNotFoundException("Application not found"));

        assertThatThrownBy(() -> interviewService.scheduleInterview(request))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(interviewRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("getInterviewById should return response when interview exists")
    void givenExistingId_getInterviewById_shouldReturnResponse() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findById(interviewId)).thenReturn(Optional.of(interview));

        InterviewResponse response = interviewService.getInterviewById(interviewId);

        assertThat(response.id()).isEqualTo(interviewId);
        assertThat(response.status()).isEqualTo(InterviewStatus.SCHEDULED);
    }

    @Test
    @DisplayName("getInterviewById should throw ResourceNotFoundException when interview missing")
    void givenMissingId_getInterviewById_shouldThrowResourceNotFoundException() {
        when(interviewRepository.findById(interviewId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interviewService.getInterviewById(interviewId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Interview not found with id: " + interviewId);
    }

    @Test
    @DisplayName("getInterviewsByApplicationId should return mapped list")
    void givenApplicationId_getInterviewsByApplicationId_shouldReturnList() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findByApplicationId(applicationId)).thenReturn(List.of(interview));

        List<InterviewResponse> responses = interviewService.getInterviewsByApplicationId(applicationId);

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().applicationId()).isEqualTo(applicationId);
    }

    @Test
    @DisplayName("getInterviewsByInterviewerId should return mapped list")
    void givenInterviewerId_getInterviewsByInterviewerId_shouldReturnList() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findByInterviewerId(interviewerId)).thenReturn(List.of(interview));

        List<InterviewResponse> responses = interviewService.getInterviewsByInterviewerId(interviewerId);

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().interviewerId()).isEqualTo(interviewerId);
    }

    @Test
    @DisplayName("getInterviewsByStatus should return mapped list")
    void givenStatus_getInterviewsByStatus_shouldReturnList() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findByStatus(InterviewStatus.SCHEDULED)).thenReturn(List.of(interview));

        List<InterviewResponse> responses = interviewService.getInterviewsByStatus(InterviewStatus.SCHEDULED);

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().status()).isEqualTo(InterviewStatus.SCHEDULED);
    }

    @Test
    @DisplayName("searchInterviews should query by application when only applicationId is given")
    void givenOnlyApplicationId_searchInterviews_shouldQueryByApplication() {
        when(interviewRepository.findByApplicationId(applicationId))
                .thenReturn(List.of(createTestInterview(InterviewStatus.SCHEDULED)));

        List<InterviewResponse> responses = interviewService.searchInterviews(applicationId, null, null);

        assertThat(responses).hasSize(1);
        verify(interviewRepository).findByApplicationId(applicationId);
    }

    @Test
    @DisplayName("searchInterviews should query by interviewer when only interviewerId is given")
    void givenOnlyInterviewerId_searchInterviews_shouldQueryByInterviewer() {
        when(interviewRepository.findByInterviewerId(interviewerId))
                .thenReturn(List.of(createTestInterview(InterviewStatus.SCHEDULED)));

        List<InterviewResponse> responses = interviewService.searchInterviews(null, interviewerId, null);

        assertThat(responses).hasSize(1);
        verify(interviewRepository).findByInterviewerId(interviewerId);
    }

    @Test
    @DisplayName("searchInterviews should query by status when only status is given")
    void givenOnlyStatus_searchInterviews_shouldQueryByStatus() {
        when(interviewRepository.findByStatus(InterviewStatus.COMPLETED))
                .thenReturn(List.of(createTestInterview(InterviewStatus.COMPLETED)));

        List<InterviewResponse> responses = interviewService.searchInterviews(null, null, InterviewStatus.COMPLETED);

        assertThat(responses).extracting(InterviewResponse::status).containsExactly(InterviewStatus.COMPLETED);
    }

    @Test
    @DisplayName("searchInterviews should reject a request without filters")
    void givenNoFilters_searchInterviews_shouldThrowIllegalArgument() {
        assertThatThrownBy(() -> interviewService.searchInterviews(null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("At least one filter parameter must be provided");
        verifyNoInteractions(interviewRepository);
    }

    @Test
    @DisplayName("searchInterviews should reject a request with more than one filter")
    void givenSeveralFilters_searchInterviews_shouldThrowIllegalArgument() {
        assertThatThrownBy(() -> interviewService.searchInterviews(applicationId, null, InterviewStatus.SCHEDULED))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Only one filter parameter can be specified");
        verifyNoInteractions(interviewRepository);
    }

    @Test
    @DisplayName("rescheduleInterview should update time and publish InterviewRescheduledEvent")
    void givenValidRequest_rescheduleInterview_shouldUpdateAndPublishEvent() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);
        Instant newTime = scheduledTime.plus(3, ChronoUnit.DAYS);
        RescheduleInterviewRequest request = new RescheduleInterviewRequest(
                newTime, 90, "https://zoom.us/new", "Rescheduling reason"
        );

        when(interviewRepository.findById(interviewId)).thenReturn(Optional.of(interview));
        when(interviewRepository.save(any(Interview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterviewResponse response = interviewService.rescheduleInterview(interviewId, request);

        assertThat(response.status()).isEqualTo(InterviewStatus.RESCHEDULED);
        assertThat(response.scheduledAt()).isEqualTo(newTime);
        assertThat(response.durationMinutes()).isEqualTo(90);

        ArgumentCaptor<InterviewRescheduledEvent> eventCaptor
                = ArgumentCaptor.forClass(InterviewRescheduledEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().interviewId()).isEqualTo(interviewId);
        assertThat(eventCaptor.getValue().newScheduledAt()).isEqualTo(newTime);
        assertThat(eventCaptor.getValue().reason()).isEqualTo("Rescheduling reason");
    }

    @Test
    @DisplayName("cancelInterview should set CANCELLED status and publish InterviewCancelledEvent")
    void givenValidRequest_cancelInterview_shouldCancelAndPublishEvent() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);
        CancelInterviewRequest request = new CancelInterviewRequest("Candidate accepted another offer");

        when(interviewRepository.findById(interviewId)).thenReturn(Optional.of(interview));
        when(interviewRepository.save(any(Interview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterviewResponse response = interviewService.cancelInterview(interviewId, request);

        assertThat(response.status()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(response.cancellationReason()).isEqualTo("Candidate accepted another offer");

        ArgumentCaptor<InterviewCancelledEvent> eventCaptor
                = ArgumentCaptor.forClass(InterviewCancelledEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().reason()).isEqualTo("Candidate accepted another offer");
    }

    @Test
    @DisplayName("completeInterview should set COMPLETED status and publish InterviewCompletedEvent")
    void givenScheduledInterview_completeInterview_shouldCompleteAndPublishEvent() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findById(interviewId)).thenReturn(Optional.of(interview));
        when(interviewRepository.save(any(Interview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterviewResponse response = interviewService.completeInterview(interviewId);

        assertThat(response.status()).isEqualTo(InterviewStatus.COMPLETED);

        ArgumentCaptor<InterviewCompletedEvent> eventCaptor
                = ArgumentCaptor.forClass(InterviewCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().interviewId()).isEqualTo(interviewId);
    }

    @Test
    @DisplayName("getAllInterviews should return all interviews ordered by scheduledAt descending")
    void givenInterviewsExist_getAllInterviews_shouldReturnOrderedList() {
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(interviewRepository.findAllByOrderByScheduledAtDesc()).thenReturn(List.of(interview));

        List<InterviewResponse> responses = interviewService.getAllInterviews();

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().id()).isEqualTo(interviewId);
    }

    @Test
    @DisplayName("getInterviewsForCandidate should fetch candidate applications and return matching interviews")
    void givenCandidateWithApplications_getInterviewsForCandidate_shouldReturnMatchingInterviews() {
        ApplicationDetails details = new ApplicationDetails(
                applicationId, vacancyId, "Jane Doe", "jane@example.com", null,
                null, ApplicationStatus.INTERVIEW, 90, null
        );
        Interview interview = createTestInterview(InterviewStatus.SCHEDULED);

        when(recruitmentApi.getApplicationsByCandidateId(candidateId)).thenReturn(List.of(details));
        when(interviewRepository.findByApplicationIdInOrderByScheduledAtDesc(List.of(applicationId)))
                .thenReturn(List.of(interview));

        List<InterviewResponse> responses = interviewService.getInterviewsForCandidate(candidateId);

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().applicationId()).isEqualTo(applicationId);
    }

    @Test
    @DisplayName("getInterviewsForCandidate should return empty list when candidate has no applications")
    void givenCandidateWithoutApplications_getInterviewsForCandidate_shouldReturnEmptyList() {
        when(recruitmentApi.getApplicationsByCandidateId(candidateId)).thenReturn(List.of());

        List<InterviewResponse> responses = interviewService.getInterviewsForCandidate(candidateId);

        assertThat(responses).isEmpty();
    }

    private Interview createTestInterview(InterviewStatus status) {
        return Interview.builder()
                .id(interviewId)
                .applicationId(applicationId)
                .interviewerId(interviewerId)
                .interviewerName("John Interviewer")
                .type(InterviewType.TECHNICAL)
                .status(status)
                .scheduledAt(scheduledTime)
                .durationMinutes(60)
                .meetingLink("https://meet.google.com/test")
                .notes("Notes")
                .createdAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .updatedAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .build();
    }
}
