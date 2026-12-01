package ua.edu.ukma.candidai.assessment.repository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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

    Page<AiAnalysisRecord> findByStatus(AiAnalysisStatus status, Pageable pageable);

    Page<AiAnalysisRecord> findByContentType(String contentType, Pageable pageable);

    Page<AiAnalysisRecord> findByStatusAndContentType(
            AiAnalysisStatus status,
            String contentType,
            Pageable pageable
    );

    default Page<AiAnalysisRecord> findHistory(
            AiAnalysisStatus status,
            String contentType,
            Pageable pageable
    ) {
        String normalizedContentType = (contentType == null || contentType.isBlank())
                ? null
                : contentType.trim().toLowerCase(Locale.ROOT);
        if (status != null && normalizedContentType != null) {
            return findByStatusAndContentType(status, normalizedContentType, pageable);
        }
        if (status != null) {
            return findByStatus(status, pageable);
        }
        if (normalizedContentType != null) {
            return findByContentType(normalizedContentType, pageable);
        }
        return findAll(pageable);
    }
}
