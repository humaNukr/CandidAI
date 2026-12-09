package ua.edu.ukma.candidai.recruitment.service.strategy;

import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;
import ua.edu.ukma.candidai.vacancy.model.JobCategory;

import java.util.List;

/**
 * Strategy pattern for the hiring bar applied to interview feedback (not to the AI resume screening).
 * Implementations are Spring beans; CandidateEvaluationServiceImpl picks the one whose
 * {@link #supports(JobCategory)} matches the vacancy's category. Used to gate the INTERVIEW -> OFFER step.
 */
public interface CandidateEvaluationStrategy {

    boolean supports(JobCategory category);

    EvaluationResult evaluate(List<InterviewFeedbackResponse> feedbacks);
}
