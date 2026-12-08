package ua.edu.ukma.candidai.recruitment.web;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import ua.edu.ukma.candidai.common.config.GlobalMapperConfig;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.model.InterviewDecision;
import ua.edu.ukma.candidai.recruitment.dto.request.SubmitInterviewFeedbackRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;
import ua.edu.ukma.candidai.recruitment.service.strategy.EvaluationResult;
import ua.edu.ukma.candidai.recruitment.web.dto.SubmitInterviewFeedbackForm;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;
import ua.edu.ukma.candidai.user.UserNotificationProfile;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

import java.util.List;

@Mapper(config = GlobalMapperConfig.class)
interface ApplicationReviewMapper {

    String DEFAULT_VACANCY_TITLE = "Вакансія";

    @Mapping(target = "app", source = "app")
    @Mapping(target = "vacancy", source = "vacancy")
    @Mapping(target = "vacancyTitle", expression = "java(resolveVacancyTitle(vacancy))")
    @Mapping(target = "statuses", expression = "java(allStatuses())")
    @Mapping(target = "decisions", expression = "java(allDecisions())")
    @Mapping(target = "canSubmitFeedback", expression = "java(canSubmitFeedback(app))")
    @Mapping(target = "canScheduleInterview", expression = "java(canScheduleInterview(app))")
    ApplicationReviewView toReviewView(
            ApplicationResponse app,
            VacancyDetails vacancy,
            List<InterviewFeedbackResponse> feedbacks,
            EvaluationResult evaluation,
            UserNotificationProfile candidateProfile,
            List<ApplicationStatus> availableStatuses,
            UpdateApplicationStatusForm defaultStatusForm,
            SubmitInterviewFeedbackForm defaultFeedbackForm
    );

    @Mapping(target = "interviewerName", source = "interviewerName", qualifiedByName = "trimToNull")
    @Mapping(target = "notes", source = "notes", qualifiedByName = "trimToNull")
    SubmitInterviewFeedbackRequest toFeedbackRequest(SubmitInterviewFeedbackForm form);

    default String resolveVacancyTitle(VacancyDetails vacancy) {
        return vacancy != null ? vacancy.title() : DEFAULT_VACANCY_TITLE;
    }

    default List<ApplicationStatus> allStatuses() {
        return List.of(ApplicationStatus.values());
    }

    default List<InterviewDecision> allDecisions() {
        return List.of(InterviewDecision.values());
    }

    default boolean canSubmitFeedback(ApplicationResponse app) {
        // UI gate matching service rule: feedback can only be submitted while in INTERVIEW
        return app != null && app.status() == ApplicationStatus.INTERVIEW;
    }

    default boolean canScheduleInterview(ApplicationResponse app) {
        // Allow scheduling during SCREENING (before transition) as well as active INTERVIEW rounds
        return app != null
                && (app.status() == ApplicationStatus.SCREENING || app.status() == ApplicationStatus.INTERVIEW);
    }

    @Named("trimToNull")
    default String trimToNull(String value) {
        // Normalize whitespace-only form inputs to null before sending to ApplicationService
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
