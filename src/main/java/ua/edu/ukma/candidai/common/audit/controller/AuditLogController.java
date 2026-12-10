package ua.edu.ukma.candidai.common.audit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.edu.ukma.candidai.common.audit.dto.AuditLogResponse;
import ua.edu.ukma.candidai.common.audit.service.AuditLogQueryService;

@Validated
@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Audit Logs", description = "Administrative read-only view of business audit events")
public class AuditLogController {

    private static final int MAX_ACTION_FILTER_LENGTH = 64;

    private final AuditLogQueryService auditLogQueryService;

    @GetMapping
    @Operation(
            summary = "List audit logs",
            description = "Returns paginated business audit records with optional filters"
    )
    @ApiResponse(responseCode = "200", description = "Audit log page retrieved")
    public Page<AuditLogResponse> listAuditLogs(
            @RequestParam(required = false) @Size(max = MAX_ACTION_FILTER_LENGTH) String action,
            @RequestParam(required = false) Boolean success,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return auditLogQueryService.findAuditLogs(action, success, pageable);
    }
}
