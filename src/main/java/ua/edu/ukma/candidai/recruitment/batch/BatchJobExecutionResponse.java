package ua.edu.ukma.candidai.recruitment.batch;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.step.StepExecution;

import java.time.LocalDateTime;

@Schema(description = "Spring Batch job execution summary")
public record BatchJobExecutionResponse(
        Long executionId,
        String jobName,
        String status,
        String exitCode,
        long readCount,
        long writeCount,
        long skipCount,
        String outputFile,
        LocalDateTime startTime,
        LocalDateTime endTime
) {

    public static BatchJobExecutionResponse from(JobExecution execution) {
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
