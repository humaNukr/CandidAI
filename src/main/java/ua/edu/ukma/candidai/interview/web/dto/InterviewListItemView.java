package ua.edu.ukma.candidai.interview.web.dto;

import ua.edu.ukma.candidai.interview.dto.InterviewResponse;

public record InterviewListItemView(
        InterviewResponse interview,
        String candidateName,
        String candidateEmail,
        boolean canModify
) {
}
