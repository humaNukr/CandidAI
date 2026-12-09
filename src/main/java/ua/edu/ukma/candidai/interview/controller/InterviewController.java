package ua.edu.ukma.candidai.interview.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ua.edu.ukma.candidai.interview.dto.CancelInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.dto.InterviewSearchQuery;
import ua.edu.ukma.candidai.interview.dto.RescheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.dto.ScheduleInterviewRequest;
import ua.edu.ukma.candidai.interview.service.InterviewService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * REST API for interviews (JWT chain). All endpoints are staff-only via method security (@PreAuthorize);
 * there is no per-interview ownership check. Business errors are mapped by GlobalExceptionHandler:
 * invalid state (e.g. completing a cancelled interview) -> 422, time in the past -> 400, unknown id -> 404.
 */
@Tag(name = "Interviews", description = "Interview scheduling and candidate feedback coordination")
@RestController
@RequestMapping("/api/v1/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviewService;

    @Operation(summary = "Schedule interview", description = "Schedules a candidate interview session")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Interview scheduled successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Application not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @PostMapping
    public ResponseEntity<InterviewResponse> scheduleInterview(
            @RequestBody @Valid ScheduleInterviewRequest request
    ) {
        InterviewResponse response = interviewService.scheduleInterview(request);
        // 201 Created with a Location header pointing at the new resource (/api/v1/interviews/{id}).
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @Operation(summary = "Get interview by ID", description = "Retrieves interview session details")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Interview found"),
            @ApiResponse(responseCode = "404", description = "Interview not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<InterviewResponse> getInterviewById(@PathVariable UUID id) {
        return ResponseEntity.ok(interviewService.getInterviewById(id));
    }

    @Operation(summary = "Get interviews", description = "Retrieves interviews with filters")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of interviews retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid filter parameters",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @GetMapping
    public ResponseEntity<List<InterviewResponse>> getInterviews(
            @Valid @ParameterObject @ModelAttribute InterviewSearchQuery query
    ) {
        return ResponseEntity.ok(interviewService.searchInterviews(
                query.applicationId(), query.interviewerId(), query.status()
        ));
    }

    @Operation(summary = "Reschedule interview", description = "Updates scheduled date/time and link")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Interview rescheduled successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Interview not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Invalid interview state transition",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @PatchMapping("/{id}/reschedule")
    public ResponseEntity<InterviewResponse> rescheduleInterview(
            @PathVariable UUID id,
            @RequestBody @Valid RescheduleInterviewRequest request
    ) {
        return ResponseEntity.ok(interviewService.rescheduleInterview(id, request));
    }

    @Operation(summary = "Cancel interview", description = "Cancels a scheduled interview session")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Interview cancelled successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Interview not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Invalid interview state transition",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @PatchMapping("/{id}/cancel")
    public ResponseEntity<InterviewResponse> cancelInterview(
            @PathVariable UUID id,
            @RequestBody @Valid CancelInterviewRequest request
    ) {
        return ResponseEntity.ok(interviewService.cancelInterview(id, request));
    }

    @Operation(summary = "Complete interview", description = "Marks interview session as completed")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Interview marked as completed"),
            @ApiResponse(responseCode = "404", description = "Interview not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Invalid interview state transition",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @PatchMapping("/{id}/complete")
    public ResponseEntity<InterviewResponse> completeInterview(@PathVariable UUID id) {
        return ResponseEntity.ok(interviewService.completeInterview(id));
    }
}
