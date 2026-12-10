package ua.edu.ukma.candidai.assessment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.common.assessment.ApplicationScreeningLookup;
import ua.edu.ukma.candidai.common.assessment.ScreeningReportView;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class ApplicationScreeningLookupImpl implements ApplicationScreeningLookup {

    private final AiAnalysisRecordRepository aiAnalysisRecordRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<ScreeningReportView> findLatestScreening(UUID applicationId) {
        if (applicationId == null) {
            return Optional.empty();
        }
        return aiAnalysisRecordRepository
                .findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                        applicationId,
                        AiAnalysisRecord.RESUME_SCREENING_CATEGORY
                )
                .map(record -> new ScreeningReportView(
                        record.getApplicationId(),
                        record.getStatus() != null ? record.getStatus().name() : null,
                        record.getMatchingScore(),
                        record.getPassed(),
                        record.getSummary(),
                        record.getStrengths() != null ? List.copyOf(record.getStrengths()) : List.of(),
                        record.getWeaknesses() != null ? List.copyOf(record.getWeaknesses()) : List.of(),
                        record.getSuggestedQuestions() != null
                                ? List.copyOf(record.getSuggestedQuestions())
                                : List.of(),
                        record.getErrorMessage(),
                        record.getCreatedAt()
                ));
    }
}
