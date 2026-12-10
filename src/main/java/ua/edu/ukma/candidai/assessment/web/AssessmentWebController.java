package ua.edu.ukma.candidai.assessment.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;
import ua.edu.ukma.candidai.assessment.web.dto.AnalyzeDocumentForm;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;

import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Controller
@RequestMapping("/assessments")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
public class AssessmentWebController {

    private static final String REDIRECT_ASSESSMENTS = "redirect:/assessments";
    private static final String VIEW_HISTORY = "assessments/history";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";

    private final AssessmentService assessmentService;
    private final DocumentVisionAnalysisService documentVisionAnalysisService;
    private final MessageSource messageSource;

    @GetMapping
    public String history(
            @RequestParam(required = false) AiAnalysisStatus status,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable,
            Model model) {
        // Web UI filters by status only (contentType=null) and shows all analysis types.
        Page<AiAnalysisHistoryItem> historyPage = assessmentService.getAnalysisHistory(status, null, pageable);
        model.addAttribute("historyPage", historyPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", AiAnalysisStatus.values());
        return VIEW_HISTORY;
    }

    @PostMapping("/analyze-document")
    public String analyzeDocument(
            @Valid @ModelAttribute AnalyzeDocumentForm uploadForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        // Surface first @ValidImageFile error via flash redirect instead of rendering a 400 page.
        if (bindingResult.hasErrors()) {
            String errorMsg = bindingResult.getAllErrors().stream()
                    .findFirst()
                    .map(DefaultMessageSourceResolvable::getDefaultMessage)
                    .orElseGet(() -> resolveMessage("assessment.validation.file.invalid",
                            new Object[]{}, "Invalid image file", locale));
            redirectAttributes.addFlashAttribute(FLASH_ERROR, errorMsg);
            return REDIRECT_ASSESSMENTS;
        }

        // Standalone recruiter upload: no applicationId, vacancyId, or custom prompt context.
        DocumentAnalysisResult result = documentVisionAnalysisService.analyzeDocument(
                uploadForm.file(), null, null, null);
        return redirectSuccess(
                redirectAttributes,
                "assessment.msg.analyzed",
                new Object[]{result.status(), result.analysis().matchingScore()},
                "Document analyzed (" + result.status() + "), score: " + result.analysis().matchingScore(),
                locale
        );
    }

    @PostMapping("/applications/{applicationId}/retry")
    public String retryScreening(
            @PathVariable UUID applicationId,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        AiScreeningResult result = assessmentService.executeScreening(applicationId);
        redirectAttributes.addFlashAttribute(
                FLASH_SUCCESS,
                resolveMessage(
                        "assessment.msg.retried",
                        new Object[]{applicationId, result.status()},
                        "AI screening executed for application " + applicationId + " with status " + result.status(),
                        locale
                )
        );
        return resolveRetryRedirect(applicationId, redirectTo);
    }

    // Surface HIRED/terminal screening blocks as flash error rather than an unrecoverable error view.
    @ExceptionHandler(InvalidStateTransitionException.class)
    public String handleInvalidScreeningState(
            InvalidStateTransitionException ex,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        log.warn("Rejected AI screening retry: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        String applicationId = resolvePathVariable(request, "applicationId");
        String redirectTo = request.getParameter("redirectTo");
        if (!applicationId.isEmpty() && "application".equalsIgnoreCase(redirectTo)) {
            return "redirect:/applications/" + applicationId;
        }
        return REDIRECT_ASSESSMENTS;
    }

    // Catch MaxUploadSizeExceededException from oversized multipart requests and flash localized feedback.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUploadSize(
            MaxUploadSizeExceededException ex,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        log.warn("Uploaded document exceeded size limit: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(
                FLASH_ERROR,
                resolveMessage("assessment.validation.file.size",
                        new Object[]{}, "File size exceeds 10MB limit", locale)
        );
        return REDIRECT_ASSESSMENTS;
    }

    // Catch UncheckedIOException from MultipartFile reads and redirect with localized flash error.
    @ExceptionHandler(UncheckedIOException.class)
    public String handleIoError(UncheckedIOException ex, RedirectAttributes redirectAttributes, Locale locale) {
        log.warn("Failed to read uploaded document image: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(
                FLASH_ERROR,
                resolveMessage("assessment.validation.file.unreadable",
                        new Object[]{}, "Cannot read uploaded image file", locale)
        );
        return REDIRECT_ASSESSMENTS;
    }

    private String redirectSuccess(
            RedirectAttributes redirectAttributes,
            String code,
            Object[] args,
            String defaultMessage,
            Locale locale) {
        redirectAttributes.addFlashAttribute(FLASH_SUCCESS, resolveMessage(code, args, defaultMessage, locale));
        return REDIRECT_ASSESSMENTS;
    }

    private String resolveMessage(String code, Object[] args, String defaultMessage, Locale locale) {
        return messageSource.getMessage(code, args, defaultMessage, locale);
    }

    private static String resolveRetryRedirect(UUID applicationId, String redirectTo) {
        // Restrict redirect target to a fixed internal destination to prevent open-redirect bugs.
        if ("application".equalsIgnoreCase(redirectTo)) {
            return "redirect:/applications/" + applicationId;
        }
        return REDIRECT_ASSESSMENTS;
    }

    private static String resolvePathVariable(HttpServletRequest request, String name) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attribute instanceof Map<?, ?> variables && variables.get(name) instanceof String value) {
            return value;
        }
        return "";
    }
}
