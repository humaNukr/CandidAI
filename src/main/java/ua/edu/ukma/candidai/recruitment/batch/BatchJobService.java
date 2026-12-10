package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import ua.edu.ukma.candidai.common.audit.annotation.AuditAction;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@RequiredArgsConstructor
public class BatchJobService {

    private static final String MANUAL_EXPORT_PREFIX = "applications-export-";
    private static final String SCHEDULED_EXPORT_PREFIX = "scheduled-applications-export-";

    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final Job applicationExportJob;
    private final CommonGenerator commonGenerator;

    @Value("${candidai.batch.export.dir:./build/batch-exports}")
    private String exportDir = "./build/batch-exports";

    @AuditAction(action = "LAUNCH_BATCH_EXPORT", description = "Launch application report export batch job")
    public BatchJobExecutionResponse launchApplicationExport(ApplicationStatus status) {
        return startExportJob(status, MANUAL_EXPORT_PREFIX);
    }

    public BatchJobExecutionResponse launchScheduledApplicationExport() {
        return startExportJob(null, SCHEDULED_EXPORT_PREFIX);
    }

    public BatchJobExecutionResponse getExecution(Long executionId) {
        JobExecution execution;
        try {
            execution = jobRepository.getJobExecution(executionId);
        } catch (EmptyResultDataAccessException ex) {
            // The JDBC JobRepository throws for an unknown id instead of returning null.
            execution = null;
        }
        if (execution == null) {
            throw new ResourceNotFoundException("Batch job execution not found: " + executionId);
        }
        return BatchJobExecutionResponse.from(execution);
    }

    public ExportFile loadExportFile(Long executionId) {
        BatchJobExecutionResponse execution = getExecution(executionId);
        String outputFile = execution.outputFile();
        if (outputFile == null || outputFile.isBlank()) {
            throw new ResourceNotFoundException("Export file not found for execution: " + executionId);
        }
        Path baseDir = Path.of(exportDir).toAbsolutePath().normalize();
        Path targetPath = baseDir.resolve(outputFile).normalize();
        // Reject path traversal even if job parameters in the repository were tampered with.
        if (!targetPath.startsWith(baseDir)) {
            throw new SecurityException("Access denied: invalid export file path");
        }
        try {
            Resource resource = new UrlResource(targetPath.toUri());
            if (!Files.isRegularFile(targetPath) || !resource.isReadable()) {
                throw new ResourceNotFoundException("Export file not found on disk: " + outputFile);
            }
            return new ExportFile(resource, targetPath.getFileName().toString());
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Export file not found: " + outputFile, ex);
        }
    }

    // Package-private hook for unit tests overriding export directory without Spring context.
    void setExportDir(String exportDir) {
        this.exportDir = exportDir;
    }

    private BatchJobExecutionResponse startExportJob(ApplicationStatus status, String filePrefix) {
        // Include unique requestedAt timestamp so Spring Batch creates a new JobInstance per launch
        long requestedAt = commonGenerator.now().toEpochMilli();
        String outputFile = filePrefix + requestedAt + ".csv";
        JobParametersBuilder paramsBuilder = new JobParametersBuilder()
                .addLong("requestedAt", requestedAt)
                .addString("outputFile", outputFile);
        if (status != null) {
            paramsBuilder.addString("status", status.name());
        }
        JobParameters jobParameters = paramsBuilder.toJobParameters();
        try {
            // Synchronous: the auto-configured JobOperator has no async TaskExecutor, so start() runs the whole job
            // in the calling thread (the HTTP request thread for manual launches) and returns a finished execution.
            // Acceptable for small exports; a large export would need an async launcher plus status polling.
            JobExecution execution = jobOperator.start(applicationExportJob, jobParameters);
            return BatchJobExecutionResponse.from(execution);
        } catch (JobExecutionException ex) {
            // Translate checked Spring Batch exceptions into IllegalStateException for uniform MVC/API handling
            throw new IllegalStateException("Failed to launch application export job: " + ex.getMessage(), ex);
        }
    }

    public record ExportFile(Resource resource, String fileName) {
    }
}
