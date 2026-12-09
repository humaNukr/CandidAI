package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.dao.EmptyResultDataAccessException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;

@ExtendWith(MockitoExtension.class)
class BatchJobServiceTest {

    @Mock
    private JobOperator jobOperator;

    @Mock
    private JobRepository jobRepository;

    @Mock
    private Job applicationExportJob;

    @Mock
    private CommonGenerator commonGenerator;

    @InjectMocks
    private BatchJobService batchJobService;

    @Test
    @DisplayName("launchApplicationExport - should wrap JobExecutionException into IllegalStateException")
    void givenJobOperatorFailure_launchApplicationExport_shouldThrowIllegalStateException() throws Exception {
        when(commonGenerator.now()).thenReturn(DEFAULT_NOW);
        when(jobOperator.start(eq(applicationExportJob), any(JobParameters.class)))
                .thenThrow(new JobExecutionAlreadyRunningException("Job already running"));

        assertThatThrownBy(() -> batchJobService.launchApplicationExport(ApplicationStatus.APPLIED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Failed to launch application export job");
    }

    @Test
    @DisplayName("getExecution - should map EmptyResultDataAccessException to ResourceNotFoundException")
    void givenUnknownExecutionId_getExecution_shouldThrowResourceNotFound() {
        when(jobRepository.getJobExecution(999L)).thenThrow(new EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> batchJobService.getExecution(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }
}
