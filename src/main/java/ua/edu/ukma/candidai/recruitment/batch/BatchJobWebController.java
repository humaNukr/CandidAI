package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.recruitment.batch.BatchJobService.ExportFile;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.nio.charset.StandardCharsets;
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
        // Skip execution lookup when executionId is omitted or non-positive (initial dashboard visit)
        if (executionId != null && executionId > 0) {
            model.addAttribute("execution", batchJobService.getExecution(executionId));
        }
        return VIEW_BATCH;
    }

    @PostMapping("/application-export")
    public String launchExport(
            @RequestParam(required = false) ApplicationStatus status,
            RedirectAttributes redirectAttributes,
            Locale locale) {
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

    @GetMapping("/executions/{executionId}/download")
    public ResponseEntity<Resource> downloadExport(@PathVariable Long executionId) {
        ExportFile exportFile = batchJobService.loadExportFile(executionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(exportFile.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString()
                )
                .body(exportFile.resource());
    }

    // Surface BatchJobService launch failures as flash banners rather than generic 500 error pages
    @ExceptionHandler(IllegalStateException.class)
    public String handleJobExecutionError(IllegalStateException ex, RedirectAttributes redirectAttributes) {
        log.warn("Failed to launch batch job: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        return REDIRECT_BATCH;
    }
}
