package ua.edu.ukma.candidai.recruitment.web;

import ua.edu.ukma.candidai.common.assessment.ScreeningReportView;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.model.InterviewDecision;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;
import ua.edu.ukma.candidai.recruitment.service.strategy.EvaluationResult;
import ua.edu.ukma.candidai.recruitment.web.dto.SubmitInterviewFeedbackForm;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.util.List;

public record ApplicationReviewView(
        ApplicationResponse app,
        VacancyDetails vacancy,
        String vacancyTitle,
        String resumeHref,
        ScreeningReportView screeningReport,
        List<InterviewFeedbackResponse> feedbacks,
        EvaluationResult evaluation,
        UserNotificationProfile candidateProfile,
        List<ApplicationStatus> statuses,
        List<ApplicationStatus> availableStatuses,
        List<InterviewDecision> decisions,
        boolean canSubmitFeedback,
        boolean canScheduleInterview,
        boolean canRunScreening,
        UpdateApplicationStatusForm defaultStatusForm,
        SubmitInterviewFeedbackForm defaultFeedbackForm
) {
}
