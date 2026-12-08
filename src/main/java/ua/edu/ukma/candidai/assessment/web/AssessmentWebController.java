package ua.edu.ukma.candidai.assessment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/**
 * Thymeleaf web controller for AI screening history, document analysis, and manual retries.
 */
@Controller
@RequestMapping("/assessments")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
public class AssessmentWebController {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final Set<String> SUPPORTED_IMAGE_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp"
    );

    private final AssessmentService assessmentService;
    private final DocumentVisionAnalysisService documentVisionAnalysisService;

    @GetMapping
    public String history(
            @RequestParam(required = false) AiAnalysisStatus status,
            @PageableDefault(size = DEFAULT_PAGE_SIZE, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable,
            Model model) {
        Page<AiAnalysisHistoryItem> historyPage = assessmentService.getAnalysisHistory(status, null, pageable);
        model.addAttribute("historyPage", historyPage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", AiAnalysisStatus.values());
        return "assessments/history";
    }

    @PostMapping("/analyze-document")
    public String analyzeDocument(
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) throws IOException {
        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please select a non-empty image file.");
            return "redirect:/assessments";
        }
        String contentType = file.getContentType();
        if (contentType == null || !SUPPORTED_IMAGE_TYPES.contains(contentType)) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "Unsupported file type. Allowed: PNG, JPEG, WEBP."
            );
            return "redirect:/assessments";
        }
        DocumentAnalysisResult result = documentVisionAnalysisService.analyzeDocument(file, null, null, null);
        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Document analyzed (" + result.status() + "), score: " + result.analysis().matchingScore()
        );
        return "redirect:/assessments";
    }

    @PostMapping("/applications/{applicationId}/retry")
    public String retryScreening(
            @PathVariable UUID applicationId,
            RedirectAttributes redirectAttributes) {
        AiScreeningResult result = assessmentService.executeScreening(applicationId);
        redirectAttributes.addFlashAttribute(
                "successMessage",
                "AI screening executed for application " + applicationId + " with status " + result.status()
        );
        return "redirect:/assessments";
    }
}
