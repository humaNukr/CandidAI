package ua.edu.ukma.candidai.recruitment.batch;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.edu.ukma.candidai.recruitment.batch.BatchJobService.ExportFile;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.nio.charset.StandardCharsets;

@Validated
@RestController
@RequestMapping("/api/v1/batch/jobs")
@RequiredArgsConstructor
@Tag(name = "Batch Jobs", description = "Endpoints for launching and monitoring Spring Batch jobs")
public class BatchJobController {

    private final BatchJobService batchJobService;

    @PostMapping("/application-export")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    @Operation(summary = "Launch application export batch job",
            description = "Exports applications to CSV using Spring Batch chunk processing")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Batch job executed"),
            @ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<BatchJobExecutionResponse> launchApplicationExport(
            @RequestParam(required = false) ApplicationStatus status) {
        return ResponseEntity.ok(batchJobService.launchApplicationExport(status));
    }

    @GetMapping("/executions/{executionId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    @Operation(summary = "Get batch job execution status",
            description = "Returns status and step metrics for a Spring Batch job execution")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Execution found"),
            @ApiResponse(responseCode = "400", description = "Invalid execution ID"),
            @ApiResponse(responseCode = "404", description = "Execution not found")
    })
    public ResponseEntity<BatchJobExecutionResponse> getExecution(
            @PathVariable @Positive Long executionId) {
        return ResponseEntity.ok(batchJobService.getExecution(executionId));
    }

    @GetMapping("/executions/{executionId}/download")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    @Operation(summary = "Download generated CSV export",
            description = "Downloads the CSV file produced by a Spring Batch application export execution")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "CSV file downloaded"),
            @ApiResponse(responseCode = "400", description = "Invalid execution ID"),
            @ApiResponse(responseCode = "404", description = "Execution or export file not found")
    })
    public ResponseEntity<Resource> downloadExport(@PathVariable @Positive Long executionId) {
        ExportFile exportFile = batchJobService.loadExportFile(executionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(exportFile.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString()
                )
                .body(exportFile.resource());
    }
}
