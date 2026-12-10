package ua.edu.ukma.candidai.common.audit.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.audit.dto.AuditLogResponse;
import ua.edu.ukma.candidai.common.audit.repository.AuditLogRepository;

@Service
@RequiredArgsConstructor
public class AuditLogQueryService {

    private final AuditLogRepository auditLogRepository;

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> findAuditLogs(String action, Boolean success, Pageable pageable) {
        return auditLogRepository.search(action, success, pageable)
                .map(AuditLogResponse::fromEntity);
    }
}
