package ua.edu.ukma.candidai.recruitment.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.recruitment.web.ApplicationReviewFacade.ResumeDownload;
import ua.edu.ukma.candidai.recruitment.web.dto.SubmitInterviewFeedbackForm;
import ua.edu.ukma.candidai.recruitment.web.dto.UpdateApplicationStatusForm;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Controller
@RequestMapping("/applications/{id}")
@RequiredArgsConstructor
public class ApplicationReviewWebController {

    private static final String VIEW_DETAIL = "applications/detail";
    private static final String REDIRECT_DETAIL_PREFIX = "redirect:/applications/";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";

    private final ApplicationReviewFacade reviewFacade;

    @GetMapping
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String viewApplicationDetail(@PathVariable UUID id, Model model, Principal principal) {
        populateReviewModel(model, id, principal);
        return VIEW_DETAIL;
    }

    @GetMapping("/resume")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public ResponseEntity<Resource> downloadResume(@PathVariable UUID id) {
        ResumeDownload resume = reviewFacade.loadResume(id);
        return ResponseEntity.ok()
                .contentType(resume.mediaType())
                // Serve inline over the session-authenticated web route so reviewers can preview PDFs/DOCX.
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(resume.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString()
                )
                .body(resume.resource());
    }

    @PostMapping("/status")
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    public String updateStatus(
            @PathVariable UUID id,
            @Valid @ModelAttribute("statusForm") UpdateApplicationStatusForm statusForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Principal principal,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            // Re-render detail view keeping the bound statusForm with validation errors intact
            populateReviewModel(model, id, principal);
            return VIEW_DETAIL;
        }

        reviewFacade.updateStatus(id, statusForm);
        return redirectSuccess(
                id,
                redirectAttributes,
                "application.status.updated",
                "Application status updated successfully!",
                locale
        );
    }

    @PostMapping("/feedbacks")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String submitFeedback(
            @PathVariable UUID id,
            @Valid @ModelAttribute("feedbackForm") SubmitInterviewFeedbackForm feedbackForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Principal principal,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            // Re-render detail view keeping the bound statusForm with validation errors intact
            populateReviewModel(model, id, principal);
            return VIEW_DETAIL;
        }

        reviewFacade.submitFeedback(id, feedbackForm, resolveEmail(principal));
        return redirectSuccess(
                id,
                redirectAttributes,
                "application.feedback.submitted",
                "Interview feedback saved successfully!",
                locale
        );
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public String handleInvalidStateTransition(
            InvalidStateTransitionException ex,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        // Extract {id} from request URI attributes since @PathVariable isn't injected in @ExceptionHandler
        String applicationId = resolvePathVariable(request, "id");
        log.warn("Rejected operation for application {}: {}", applicationId, ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        return REDIRECT_DETAIL_PREFIX + applicationId;
    }

    private String redirectSuccess(
            UUID id,
            RedirectAttributes redirectAttributes,
            String messageCode,
            String defaultMessage,
            Locale locale) {
        redirectAttributes.addFlashAttribute(
                FLASH_SUCCESS,
                reviewFacade.resolveMessage(messageCode, defaultMessage, locale)
        );
        return REDIRECT_DETAIL_PREFIX + id;
    }

    private void populateReviewModel(Model model, UUID applicationId, Principal principal) {
        ApplicationReviewView view = reviewFacade.loadReviewView(applicationId, resolveEmail(principal));
        model.addAttribute("app", view.app());
        model.addAttribute("vacancy", view.vacancy());
        model.addAttribute("vacancyTitle", view.vacancyTitle());
        model.addAttribute("resumeHref", view.resumeHref());
        model.addAttribute("screeningReport", view.screeningReport());
        model.addAttribute("feedbacks", view.feedbacks());
        model.addAttribute("evaluation", view.evaluation());
        model.addAttribute("candidateProfile", view.candidateProfile());
        model.addAttribute("statuses", view.statuses());
        model.addAttribute("availableStatuses", view.availableStatuses());
        model.addAttribute("decisions", view.decisions());
        model.addAttribute("canSubmitFeedback", view.canSubmitFeedback());
        model.addAttribute("canScheduleInterview", view.canScheduleInterview());
        model.addAttribute("canRunScreening", view.canRunScreening());
        // Preserve user-submitted forms carrying BindingResult errors on validation re-renders
        if (!model.containsAttribute("statusForm")) {
            model.addAttribute("statusForm", view.defaultStatusForm());
        }
        if (!model.containsAttribute("feedbackForm")) {
            model.addAttribute("feedbackForm", view.defaultFeedbackForm());
        }
    }

    private String resolveEmail(Principal principal) {
        return principal != null ? principal.getName() : null;
    }

    private String resolvePathVariable(HttpServletRequest request, String name) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attribute instanceof Map<?, ?> variables && variables.get(name) instanceof String value) {
            return value;
        }
        return "";
    }
}
