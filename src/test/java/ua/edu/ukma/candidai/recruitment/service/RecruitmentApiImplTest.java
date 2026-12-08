package ua.edu.ukma.candidai.recruitment.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;

@ExtendWith(MockitoExtension.class)
class RecruitmentApiImplTest {

    @Mock
    private ApplicationService applicationService;

    @InjectMocks
    private RecruitmentApiImpl recruitmentApi;

    @Test
    @DisplayName("getApplication should return ApplicationDetails when application exists")
    void givenExistingApplication_getApplication_shouldReturnDetails() {
        ApplicationResponse response = anApplicationResponse(ApplicationStatus.SCREENING, 88, "Promising candidate");
        ApplicationDetails expected = anApplicationDetails();

        when(applicationService.getById(DEFAULT_APPLICATION_ID)).thenReturn(response);

        ApplicationDetails actual = recruitmentApi.getApplication(DEFAULT_APPLICATION_ID);

        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    @DisplayName("getApplication should propagate ResourceNotFoundException when application not found")
    void givenNonExistentApplication_getApplication_shouldThrowException() {
        when(applicationService.getById(DEFAULT_APPLICATION_ID))
                .thenThrow(new ResourceNotFoundException("Application not found with id: " + DEFAULT_APPLICATION_ID));

        assertThatThrownBy(() -> recruitmentApi.getApplication(DEFAULT_APPLICATION_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Application not found with id: " + DEFAULT_APPLICATION_ID);
    }

    @Test
    @DisplayName("updateStatus with 3 params should delegate with null matching score")
    void givenStatusAndComment_updateStatus_shouldDelegateWithNullScore() {
        recruitmentApi.updateStatus(DEFAULT_APPLICATION_ID, ApplicationStatus.INTERVIEW, "Passed screening");

        verify(applicationService).updateStatus(
                DEFAULT_APPLICATION_ID,
                anUpdateStatusRequest(ApplicationStatus.INTERVIEW, "Passed screening")
        );
    }

    @Test
    @DisplayName("updateStatus with 4 params should delegate with matching score")
    void givenStatusScoreAndComment_updateStatus_shouldDelegateWithScore() {
        recruitmentApi.updateStatus(DEFAULT_APPLICATION_ID, ApplicationStatus.INTERVIEW, 92, "High score");

        verify(applicationService).updateStatus(
                DEFAULT_APPLICATION_ID,
                anUpdateStatusRequest(ApplicationStatus.INTERVIEW, "High score", 92)
        );
    }

    @Test
    @DisplayName("getApplicationsByCandidateId should return mapped list of candidate applications")
    void givenCandidateId_getApplicationsByCandidateId_shouldReturnDetailsList() {
        ApplicationResponse response = anApplicationResponse(ApplicationStatus.INTERVIEW, 88, "Interview scheduled");
        ApplicationDetails expected = anApplicationDetails(ApplicationStatus.INTERVIEW, 88, "Interview scheduled");

        when(applicationService.getApplicationsByCandidate(DEFAULT_CANDIDATE_ID)).thenReturn(List.of(response));

        List<ApplicationDetails> actual = recruitmentApi.getApplicationsByCandidateId(DEFAULT_CANDIDATE_ID);

        assertThat(actual).usingRecursiveComparison().isEqualTo(List.of(expected));
    }
}
