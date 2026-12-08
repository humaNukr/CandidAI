package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.context.MessageSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.util.Locale;

@Slf4j
@Controller
@RequestMapping("/admin/batch")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class BatchJobWebController {

    private static final String REDIRECT_BATCH = "redirect:/admin/batch";
    private static final String VIEW_BATCH = "admin/batch";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";

    private final BatchJobService batchJobService;
    private final MessageSource messageSource;

    @GetMapping
    public String batchDashboard(@RequestParam(required = false) Long executionId, Model model) {
        model.addAttribute("statuses", ApplicationStatus.values());
        if (executionId != null && executionId > 0) {
            model.addAttribute("execution", batchJobService.getExecution(executionId));
        }
        return VIEW_BATCH;
    }

    @PostMapping("/application-export")
    public String launchExport(
            @RequestParam(required = false) ApplicationStatus status,
            RedirectAttributes redirectAttributes,
            Locale locale) throws Exception {
        BatchJobExecutionResponse execution = batchJobService.launchApplicationExport(status);
        String successMsg = messageSource.getMessage(
                "batch.msg.started",
                new Object[]{execution.executionId(), execution.status()},
                "Batch job #" + execution.executionId() + " finished with status " + execution.status(),
                locale
        );
        redirectAttributes.addFlashAttribute(FLASH_SUCCESS, successMsg);
        return REDIRECT_BATCH + "?executionId=" + execution.executionId();
    }

    @ExceptionHandler(JobExecutionException.class)
    public String handleJobExecutionError(JobExecutionException ex, RedirectAttributes redirectAttributes) {
        log.warn("Failed to launch batch job: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        return REDIRECT_BATCH;
    }
}
