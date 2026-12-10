package ua.edu.ukma.candidai.recruitment.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;
import ua.edu.ukma.candidai.recruitment.service.ApplicationService;
import ua.edu.ukma.candidai.recruitment.web.ApplyWebFacade.ApplyPageState;
import ua.edu.ukma.candidai.recruitment.web.ApplyWebFacade.ApplySubmission;
import ua.edu.ukma.candidai.recruitment.web.dto.ApplyForm;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Controller
@RequestMapping("/vacancies/{vacancyId}")
@RequiredArgsConstructor
public class ApplicationWebController {

    private static final String APPLY_FORM_VIEW = "applications/apply-form";
    private static final String REDIRECT_VACANCIES = "redirect:/vacancies";
    private static final String ERROR_MESSAGE = "errorMessage";
    private static final String SUCCESS_MESSAGE = "successMessage";

    private final ApplyWebFacade applyWebFacade;
    private final ApplicationService applicationService;
    private final MessageSource messageSource;

    @GetMapping("/apply")
    @PreAuthorize("hasRole('CANDIDATE')")
    public String showApplyForm(
            @PathVariable UUID vacancyId,
            Model model,
            Authentication authentication) {

        populateVacancyDetails(vacancyId, model);
        ApplyPageState state = applyWebFacade.loadApplyPage(vacancyId, currentEmail(authentication));
        model.addAttribute("form", state.form());
        populateEditState(state, model);
        return APPLY_FORM_VIEW;
    }

    @PostMapping("/apply")
    @PreAuthorize("hasRole('CANDIDATE')")
    public String submitApplication(
            @PathVariable UUID vacancyId,
            @Valid @ModelAttribute("form") ApplyForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Authentication authentication,
            Locale locale) {

        String email = currentEmail(authentication);
        ApplyPageState editState = applyWebFacade.loadEditState(vacancyId, email);
        validateResumeFile(form, editState.edit(), bindingResult, locale);

        if (bindingResult.hasErrors()) {
            populateVacancyDetails(vacancyId, model);
            populateEditState(editState, model);
            return APPLY_FORM_VIEW;
        }

        try {
            ApplySubmission submission = applyWebFacade.submit(vacancyId, email, form);
            return switch (submission.outcome()) {
                case CANDIDATE_NOT_FOUND -> {
                    bindingResult.reject(
                            "application.candidate.notFound",
                            message("application.candidate.notFound", locale)
                    );
                    populateVacancyDetails(vacancyId, model);
                    populateEditState(editState, model);
                    yield APPLY_FORM_VIEW;
                }
                case LOCKED -> redirectWithMessage(redirectAttributes, ERROR_MESSAGE,
                        message("application.apply.locked", locale, submission.status()));
                case UPDATED -> redirectWithMessage(redirectAttributes, SUCCESS_MESSAGE,
                        message("application.apply.updated", locale));
                case CREATED -> redirectWithMessage(redirectAttributes, SUCCESS_MESSAGE,
                        message("application.apply.success", locale));
            };
        // Handle concurrent duplicate submits (e.g., double-click or race with another email match)
        } catch (DuplicateResourceException ex) {
            log.warn("Application duplicate submission for vacancy {}: {}", vacancyId, ex.getMessage());
            return redirectWithMessage(redirectAttributes, ERROR_MESSAGE,
                    message("application.apply.duplicate", locale));
        } catch (InvalidStateTransitionException ex) {
            log.warn("Application submission error for vacancy {}: {}", vacancyId, ex.getMessage());
            return redirectWithMessage(redirectAttributes, ERROR_MESSAGE, ex.getMessage());
        }
    }

    @GetMapping("/applications")
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    public String viewApplications(
            @PathVariable UUID vacancyId,
            @RequestParam(required = false) ApplicationStatus status,
            Model model) {

        populateVacancyDetails(vacancyId, model);
        List<ApplicationResponse> applications = applicationService.getApplicationsByVacancy(vacancyId, true);
        if (status != null) {
            applications = applications.stream()
                    .filter(app -> app.status() == status)
                    .toList();
        }
        model.addAttribute("applications", applications);
        model.addAttribute("resumeHrefs", applyWebFacade.resolveResumeHrefs(applications));
        model.addAttribute("statuses", ApplicationStatus.values());
        model.addAttribute("selectedStatus", status);
        return "applications/list";
    }

    private void validateResumeFile(ApplyForm form, boolean isEdit, BindingResult bindingResult, Locale locale) {
        if (!ApplyWebFacade.hasUploadedFile(form.resumeFile())) {
            // New applications require a file upload; edits keep the previously uploaded resume.
            if (!isEdit && !bindingResult.hasFieldErrors("resumeFile")) {
                bindingResult.rejectValue(
                        "resumeFile",
                        "application.resumeFile.required",
                        message("application.resumeFile.required", locale)
                );
            }
            return;
        }
        if (!ApplyWebFacade.isSupportedResumeExtension(form.resumeFile())) {
            bindingResult.rejectValue(
                    "resumeFile",
                    "application.resumeFile.invalidType",
                    message("application.resumeFile.invalidType", locale)
            );
        } else if (form.resumeFile().getSize() > ApplyWebFacade.MAX_RESUME_SIZE_BYTES) {
            bindingResult.rejectValue(
                    "resumeFile",
                    "application.resumeFile.tooLarge",
                    message("application.resumeFile.tooLarge", locale)
            );
        }
    }

    private static String currentEmail(Authentication authentication) {
        return authentication != null ? authentication.getName() : null;
    }

    private static void populateEditState(ApplyPageState state, Model model) {
        model.addAttribute("isEdit", state.edit());
        model.addAttribute("canEdit", state.canEdit());
        if (state.applicationStatus() != null) {
            model.addAttribute("applicationStatus", state.applicationStatus());
        }
        if (state.existingResumeName() != null) {
            model.addAttribute("existingResumeName", state.existingResumeName());
        }
    }

    private void populateVacancyDetails(UUID vacancyId, Model model) {
        model.addAttribute("vacancyId", vacancyId);
        model.addAttribute("vacancyTitle", applyWebFacade.resolveVacancyTitle(vacancyId));
    }

    private String message(String code, Locale locale, Object... args) {
        return messageSource.getMessage(code, args, locale);
    }

    private static String redirectWithMessage(RedirectAttributes redirectAttributes, String key, String message) {
        redirectAttributes.addFlashAttribute(key, message);
        return REDIRECT_VACANCIES;
    }
}
