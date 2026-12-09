package ua.edu.ukma.candidai.interview.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.validation.ValidInterviewSearch;

import java.util.UUID;

@Schema(description = "Search filters for querying interviews (exactly one parameter must be provided)")
@ValidInterviewSearch
public record InterviewSearchQuery(
        @Schema(description = "Filter by application ID")
        UUID applicationId,

        @Schema(description = "Filter by interviewer ID")
        UUID interviewerId,

        @Schema(description = "Filter by interview status")
        InterviewStatus status
) {
}
