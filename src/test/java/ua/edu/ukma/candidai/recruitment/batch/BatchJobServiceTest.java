package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.dao.EmptyResultDataAccessException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.nio.file.Files;
import java.nio.file.Path;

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

    @Test
    @DisplayName("loadExportFile - should load generated CSV file when present on disk")
    void givenExistingCsvFile_loadExportFile_shouldReturnResource(@TempDir Path tempDir) throws Exception {
        Path csv = Files.writeString(tempDir.resolve("export-1.csv"), "id,name\n");
        JobParameters params = new JobParametersBuilder().addString("outputFile", csv.getFileName().toString())
                .toJobParameters();
        JobExecution execution = new JobExecution(1L, new JobInstance(1L, "applicationExportJob"), params);
        when(jobRepository.getJobExecution(1L)).thenReturn(execution);
        batchJobService.setExportDir(tempDir.toString());

        BatchJobService.ExportFile result = batchJobService.loadExportFile(1L);

        assertThat(result.fileName()).isEqualTo("export-1.csv");
        assertThat(result.resource().exists()).isTrue();
    }

    @Test
    @DisplayName("loadExportFile - should reject path traversal in outputFile parameter")
    void givenTraversalPath_loadExportFile_shouldThrowSecurityException(@TempDir Path tempDir) {
        JobParameters params = new JobParametersBuilder().addString("outputFile", "../secret.csv")
                .toJobParameters();
        JobExecution execution = new JobExecution(2L, new JobInstance(2L, "applicationExportJob"), params);
        when(jobRepository.getJobExecution(2L)).thenReturn(execution);
        batchJobService.setExportDir(tempDir.toString());

        assertThatThrownBy(() -> batchJobService.loadExportFile(2L))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    @DisplayName("loadExportFile - should throw ResourceNotFoundException when execution has no outputFile")
    void givenExecutionWithoutOutputFile_loadExportFile_shouldThrowResourceNotFound() {
        JobExecution execution = new JobExecution(3L, new JobInstance(3L, "applicationExportJob"), new JobParameters());
        when(jobRepository.getJobExecution(3L)).thenReturn(execution);

        assertThatThrownBy(() -> batchJobService.loadExportFile(3L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("3");
    }

    @Test
    @DisplayName("loadExportFile - should throw ResourceNotFoundException when the CSV is missing on disk")
    void givenMissingCsvOnDisk_loadExportFile_shouldThrowResourceNotFound(@TempDir Path tempDir) {
        JobParameters params = new JobParametersBuilder().addString("outputFile", "absent.csv").toJobParameters();
        JobExecution execution = new JobExecution(4L, new JobInstance(4L, "applicationExportJob"), params);
        when(jobRepository.getJobExecution(4L)).thenReturn(execution);
        batchJobService.setExportDir(tempDir.toString());

        assertThatThrownBy(() -> batchJobService.loadExportFile(4L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("absent.csv");
    }
}
