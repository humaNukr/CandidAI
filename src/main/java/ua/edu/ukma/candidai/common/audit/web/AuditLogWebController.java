package ua.edu.ukma.candidai.common.audit.web;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ua.edu.ukma.candidai.common.audit.dto.AuditLogResponse;
import ua.edu.ukma.candidai.common.audit.service.AuditLogQueryService;

@Controller
@RequestMapping("/admin/audit")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AuditLogWebController {

    private static final int PAGE_SIZE = 20;

    private final AuditLogQueryService auditLogQueryService;

    @GetMapping
    public String listAuditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Boolean success,
            @PageableDefault(size = PAGE_SIZE, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            Model model
    ) {
        Page<AuditLogResponse> auditPage = auditLogQueryService.findAuditLogs(action, success, pageable);
        model.addAttribute("auditPage", auditPage);
        model.addAttribute("selectedAction", action);
        model.addAttribute("selectedSuccess", success);
        return "admin/audit";
    }
}
