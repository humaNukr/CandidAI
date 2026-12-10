package ua.edu.ukma.candidai.common.audit.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.audit.model.AuditLogEntity;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLogEntity, UUID> {

    List<AuditLogEntity> findByActionOrderByCreatedAtDesc(String action);

    List<AuditLogEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<AuditLogEntity> findBySuccessFalseOrderByCreatedAtDesc();

    // Explicit CAST(:action AS string) prevents PostgreSQL bytea inference on null/blank parameters.
    @Query("""
            SELECT a FROM AuditLogEntity a
            WHERE (
                CAST(:action AS string) IS NULL
                OR TRIM(CAST(:action AS string)) = ''
                OR LOWER(a.action) LIKE LOWER(CONCAT('%', TRIM(CAST(:action AS string)), '%'))
            )
              AND (:success IS NULL OR a.success = :success)
            """)
    Page<AuditLogEntity> search(
            @Param("action") String action,
            @Param("success") Boolean success,
            Pageable pageable
    );

    @Modifying
    @Transactional
    int deleteByCreatedAtBefore(Instant cutoff);
}
