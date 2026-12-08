package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

/**
 * Admin Thymeleaf controller for launching and inspecting Spring Batch jobs.
 */
@Controller
@RequestMapping("/admin/batch")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BatchJobWebController {

    private final BatchJobService batchJobService;

    @GetMapping
    public String batchDashboard(
            @RequestParam(required = false) Long executionId,
            Model model) {
        model.addAttribute("statuses", ApplicationStatus.values());
        if (executionId != null && executionId > 0) {
            model.addAttribute("execution", batchJobService.getExecution(executionId));
        }
        return "admin/batch";
    }

    @PostMapping("/application-export")
    public String launchExport(
            @RequestParam(required = false) ApplicationStatus status,
            RedirectAttributes redirectAttributes) throws Exception {
        BatchJobExecutionResponse execution = batchJobService.launchApplicationExport(status);
        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Batch job #" + execution.executionId() + " finished with status " + execution.status()
        );
        return "redirect:/admin/batch?executionId=" + execution.executionId();
    }
}
