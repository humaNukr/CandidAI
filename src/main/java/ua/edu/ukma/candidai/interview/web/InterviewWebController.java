package ua.edu.ukma.candidai.interview.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.interview.dto.InterviewResponse;
import ua.edu.ukma.candidai.interview.model.InterviewStatus;
import ua.edu.ukma.candidai.interview.model.InterviewType;
import ua.edu.ukma.candidai.interview.web.dto.CancelInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.RescheduleInterviewForm;
import ua.edu.ukma.candidai.interview.web.dto.ScheduleInterviewForm;

import java.security.Principal;
import java.util.Locale;
import java.util.UUID;

/**
 * Thymeleaf UI for interviews (session-based web security chain, CSRF on). Staff roles manage interviews;
 * authorization is role-based only, so any TECH_LEAD/RECRUITER/ADMIN can change any interview (no ownership
 * check). Candidates only get the read-only "/my" list of interviews for their own applications.
 * Uses the Post/Redirect/Get pattern: successful POSTs redirect with a flash message.
 */
@Slf4j
@Controller
@RequestMapping("/interviews")
@RequiredArgsConstructor
public class InterviewWebController {

    private static final String INTERVIEWS_PATH = "/interviews";
    private static final String REDIRECT_INTERVIEWS = "redirect:/interviews";
    private static final String REDIRECT_NEW_INTERVIEW = "redirect:/interviews/new?applicationId=";
    private static final String VIEW_LIST = "interviews/list";
    private static final String VIEW_MY_LIST = "interviews/my-list";
    private static final String VIEW_SCHEDULE_FORM = "interviews/form";
    private static final String VIEW_RESCHEDULE_FORM = "interviews/reschedule-form";
    private static final String VIEW_CANCEL_FORM = "interviews/cancel-form";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";
    private static final String INTERVIEW_ATTRIBUTE = "interview";

    private final InterviewWebFacade interviewWebFacade;

    @GetMapping
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String listInterviews(
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean mine,
            @RequestParam(required = false) UUID applicationId,
            Model model,
            Principal principal) {
        model.addAttribute("items",
                interviewWebFacade.getInterviews(status, mine, applicationId, resolveEmail(principal)));
        model.addAttribute("statuses", InterviewStatus.values());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("mine", mine);
        model.addAttribute("selectedApplicationId", applicationId);
        return VIEW_LIST;
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CANDIDATE')")
    public String listMyInterviews(Model model, Principal principal) {
        model.addAttribute("interviews", interviewWebFacade.getMyInterviews(resolveEmail(principal)));
        return VIEW_MY_LIST;
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String showScheduleForm(
            @RequestParam UUID applicationId,
            Model model,
            Principal principal) {
        model.addAttribute("candidateApp", interviewWebFacade.getApplicationContext(applicationId));
        model.addAttribute("types", InterviewType.values());
        model.addAttribute("form",
                interviewWebFacade.buildScheduleForm(applicationId, resolveEmail(principal)));
        return VIEW_SCHEDULE_FORM;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String scheduleInterview(
            @Valid @ModelAttribute("form") ScheduleInterviewForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Principal principal,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            populateScheduleFormContext(form.applicationId(), model);
            return VIEW_SCHEDULE_FORM;
        }

        interviewWebFacade.schedule(form, resolveEmail(principal));
        return redirectSuccess(
                redirectAttributes,
                "interview.msg.scheduled",
                "Interview scheduled successfully!",
                locale
        );
    }

    @GetMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String showRescheduleForm(@PathVariable UUID id, Model model) {
        InterviewResponse interview = interviewWebFacade.getInterview(id);
        model.addAttribute(INTERVIEW_ATTRIBUTE, interview);
        model.addAttribute("form", interviewWebFacade.buildRescheduleForm(interview));
        return VIEW_RESCHEDULE_FORM;
    }

    @PostMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String rescheduleInterview(
            @PathVariable UUID id,
            @Valid @ModelAttribute("form") RescheduleInterviewForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            model.addAttribute(INTERVIEW_ATTRIBUTE, interviewWebFacade.getInterview(id));
            return VIEW_RESCHEDULE_FORM;
        }

        interviewWebFacade.reschedule(id, form);
        return redirectSuccess(
                redirectAttributes,
                "interview.msg.rescheduled",
                "Interview rescheduled successfully!",
                locale
        );
    }

    @GetMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String showCancelForm(@PathVariable UUID id, Model model) {
        model.addAttribute(INTERVIEW_ATTRIBUTE, interviewWebFacade.getInterview(id));
        model.addAttribute("form", CancelInterviewForm.empty());
        return VIEW_CANCEL_FORM;
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String cancelInterview(
            @PathVariable UUID id,
            @Valid @ModelAttribute("form") CancelInterviewForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            model.addAttribute(INTERVIEW_ATTRIBUTE, interviewWebFacade.getInterview(id));
            return VIEW_CANCEL_FORM;
        }

        interviewWebFacade.cancel(id, form);
        return redirectSuccess(redirectAttributes, "interview.msg.cancelled", "Interview cancelled.", locale);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String completeInterview(
            @PathVariable UUID id,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        interviewWebFacade.complete(id);
        return redirectSuccess(redirectAttributes, "interview.msg.completed", "Interview marked as completed!", locale);
    }

    // Surface business rule violations via flash banner instead of a generic error page.
    // A controller-local @ExceptionHandler takes precedence over @ControllerAdvice (WebExceptionAdvice),
    // so for this controller these two exceptions never reach the shared 4xx error view.
    @ExceptionHandler({InvalidStateTransitionException.class, IllegalArgumentException.class})
    public String handleInterviewActionError(
            RuntimeException ex,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        log.warn("Interview action failed on {}: {}", request.getRequestURI(), ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        return resolveErrorRedirect(request);
    }

    private String redirectSuccess(
            RedirectAttributes redirectAttributes,
            String messageCode,
            String defaultMessage,
            Locale locale) {
        redirectAttributes.addFlashAttribute(
                FLASH_SUCCESS,
                interviewWebFacade.resolveMessage(messageCode, defaultMessage, locale)
        );
        return REDIRECT_INTERVIEWS;
    }

    private void populateScheduleFormContext(UUID applicationId, Model model) {
        model.addAttribute("candidateApp", interviewWebFacade.findApplicationContext(applicationId));
        model.addAttribute("types", InterviewType.values());
    }

    private String resolveErrorRedirect(HttpServletRequest request) {
        String applicationId = request.getParameter("applicationId");
        // Preserve validated applicationId UUID when scheduling fails so the user stays on the form.
        if (INTERVIEWS_PATH.equals(request.getRequestURI())
                && applicationId != null
                && !applicationId.isBlank()) {
            try {
                UUID parsedId = UUID.fromString(applicationId.trim());
                return REDIRECT_NEW_INTERVIEW + parsedId;
            } catch (IllegalArgumentException ex) {
                return REDIRECT_INTERVIEWS;
            }
        }
        return REDIRECT_INTERVIEWS;
    }

    private String resolveEmail(Principal principal) {
        return principal != null ? principal.getName() : null;
    }
}
