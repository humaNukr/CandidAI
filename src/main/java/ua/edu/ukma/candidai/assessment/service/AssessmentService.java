package ua.edu.ukma.candidai.assessment.service;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;

public interface AssessmentService {

    AiScreeningResult executeScreening(UUID applicationId);

    AiScreeningResult getScreeningResult(UUID applicationId);

    Page<AiAnalysisHistoryItem> getAnalysisHistory(
            AiAnalysisStatus status,
            String contentType,
            Pageable pageable
    );
}
