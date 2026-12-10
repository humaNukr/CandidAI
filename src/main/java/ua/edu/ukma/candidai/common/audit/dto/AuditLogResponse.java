package ua.edu.ukma.candidai.common.audit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ua.edu.ukma.candidai.common.audit.model.AuditLogEntity;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Audit log entry")
public record AuditLogResponse(
        UUID id,
        String action,
        String className,
        String methodName,
        UUID userId,
        String userEmail,
        String userRole,
        String traceId,
        String clientIp,
        Long executionTimeMs,
        boolean success,
        String errorMessage,
        String exceptionClass,
        Instant createdAt
) {

    public static AuditLogResponse fromEntity(AuditLogEntity entity) {
        return new AuditLogResponse(
                entity.getId(),
                entity.getAction(),
                entity.getClassName(),
                entity.getMethodName(),
                entity.getUserId(),
                entity.getUserEmail(),
                entity.getUserRole(),
                entity.getTraceId(),
                entity.getClientIp(),
                entity.getExecutionTimeMs(),
                entity.isSuccess(),
                entity.getErrorMessage(),
                entity.getExceptionClass(),
                entity.getCreatedAt()
        );
    }
}
