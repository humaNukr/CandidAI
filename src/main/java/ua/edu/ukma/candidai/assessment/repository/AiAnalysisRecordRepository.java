package ua.edu.ukma.candidai.assessment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;

@Repository
public interface AiAnalysisRecordRepository extends JpaRepository<AiAnalysisRecord, UUID> {

    Optional<AiAnalysisRecord> findTopByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    Optional<AiAnalysisRecord> findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
            UUID applicationId,
            String category
    );

    List<AiAnalysisRecord> findAllByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    @Query("""
            SELECT r FROM AiAnalysisRecord r
            WHERE (:status IS NULL OR r.status = :status)
              AND (
                CAST(:contentType AS string) IS NULL
                OR TRIM(CAST(:contentType AS string)) = ''
                OR LOWER(r.contentType) = LOWER(TRIM(CAST(:contentType AS string)))
              )
            """)
    Page<AiAnalysisRecord> findHistory(
            @Param("status") AiAnalysisStatus status,
            @Param("contentType") String contentType,
            Pageable pageable
    );
}
