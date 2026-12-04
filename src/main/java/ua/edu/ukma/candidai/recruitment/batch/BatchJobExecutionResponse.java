package ua.edu.ukma.candidai.recruitment.batch;

import io.swagger.v3.oas.annotations.media.Schema;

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
}
