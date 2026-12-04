package ua.edu.ukma.candidai.recruitment.batch;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.edu.ukma.candidai.common.audit.annotation.AuditAction;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

@RestController
@RequestMapping("/api/v1/batch/jobs")
@RequiredArgsConstructor
@Tag(name = "Batch Jobs", description = "Endpoints for launching and monitoring Spring Batch jobs")
public class BatchJobController {

    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final Job applicationExportJob;
    private final CommonGenerator commonGenerator;

    @PostMapping("/application-export")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    @AuditAction(action = "LAUNCH_BATCH_EXPORT", description = "Launch application report export batch job")
    @Operation(summary = "Launch application export batch job",
            description = "Exports applications to CSV using Spring Batch chunk processing")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Batch job executed"),
            @ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<BatchJobExecutionResponse> launchApplicationExport(
            @RequestParam(required = false) ApplicationStatus status) throws Exception {
        String outputFile = "applications-export-" + commonGenerator.now().toEpochMilli() + ".csv";
        JobParametersBuilder paramsBuilder = new JobParametersBuilder()
                .addLong("requestedAt", commonGenerator.now().toEpochMilli())
                .addString("outputFile", outputFile);
        if (status != null) {
            paramsBuilder.addString("status", status.name());
        }
        JobParameters jobParameters = paramsBuilder.toJobParameters();
        JobExecution execution = jobOperator.start(applicationExportJob, jobParameters);
        return ResponseEntity.ok(toResponse(execution));
    }

    @GetMapping("/executions/{executionId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    @Operation(summary = "Get batch job execution status",
            description = "Returns status and step metrics for a Spring Batch job execution")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Execution found"),
            @ApiResponse(responseCode = "404", description = "Execution not found")
    })
    public ResponseEntity<BatchJobExecutionResponse> getExecution(@PathVariable Long executionId) {
        JobExecution execution = jobRepository.getJobExecution(executionId);
        if (execution == null) {
            throw new ResourceNotFoundException("Batch job execution not found: " + executionId);
        }
        return ResponseEntity.ok(toResponse(execution));
    }

    private BatchJobExecutionResponse toResponse(JobExecution execution) {
        long readCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getReadCount)
                .sum();
        long writeCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getWriteCount)
                .sum();
        long skipCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getSkipCount)
                .sum();
        String outputFile = execution.getJobParameters().getString("outputFile", "");
        return new BatchJobExecutionResponse(
                execution.getId(),
                execution.getJobInstance().getJobName(),
                execution.getStatus().name(),
                execution.getExitStatus().getExitCode(),
                readCount,
                writeCount,
                skipCount,
                outputFile,
                execution.getStartTime(),
                execution.getEndTime()
        );
    }
}
