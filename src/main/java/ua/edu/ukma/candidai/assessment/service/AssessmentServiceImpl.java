package ua.edu.ukma.candidai.assessment.service;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.ScreeningStatus;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.repository.AiAnalysisRecordRepository;
import ua.edu.ukma.candidai.common.exception.InvalidStateTransitionException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.vacancy.VacancyApi;
import ua.edu.ukma.candidai.vacancy.VacancyDetails;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentServiceImpl implements AssessmentService {

    private static final String DEFAULT_RESUME_FILE_NAME = "resume.txt";
    private static final String CONTENT_TYPE_PDF = "application/pdf";
    private static final String CONTENT_TYPE_DOCX
            = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String CONTENT_TYPE_TEXT = "text/plain";

    private final AiScreeningService aiScreeningService;
    private final AiAnalysisRecordRepository aiAnalysisRecordRepository;
    private final ResumeContentExtractor resumeContentExtractor;
    private final RecruitmentApi recruitmentApi;
    private final VacancyApi vacancyApi;
    private final CommonGenerator commonGenerator;

    // One transaction covers the record insert and the status change, so both commit or roll back together.
    // Trade-off: the DB transaction (and its pooled connection) stays open during the slow Gemini HTTP call.
    // Called from AssessmentEventListener (async, after apply commits) and manually from REST/web controllers.
    @Override
    @Transactional
    public AiScreeningResult executeScreening(UUID applicationId) {
        log.info("Executing AI screening for application: {}", applicationId);

        ApplicationDetails application = recruitmentApi.getApplication(applicationId);
        // A hired candidate is final: refuse before spending an LLM call or persisting a record.
        if (application.status() == ApplicationStatus.HIRED) {
            throw new InvalidStateTransitionException(
                    "Cannot run AI screening for an already hired application: " + applicationId);
        }
        log.debug("Retrieved application details: candidateName='{}', vacancyId={}",
                application.candidateName(), application.vacancyId());
        VacancyDetails vacancy = vacancyApi.getVacancyDetails(application.vacancyId());
        log.debug("Retrieved vacancy details: title='{}'", vacancy.title());

        // Falls back to a synthetic summary if the resume file is missing or unparseable.
        String resumeText = resumeContentExtractor.extractText(
                application.resumeUrl(),
                application.candidateName()
        );
        log.debug("Extracted resume text with length={} for candidate='{}'",
                resumeText != null ? resumeText.length() : 0, application.candidateName());

        long startNanos = System.nanoTime();
        AiScreeningResult result = aiScreeningService.screenCandidate(applicationId, resumeText, vacancy);
        long processingTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        log.debug("Received AI screening result: status={}, score={}, passed={}, durationMs={}",
                result.status(), result.matchingScore(), result.passed(), processingTimeMs);

        String fileName = extractFileName(application.resumeUrl());
        String contentType = resolveContentType(fileName);
        // Always persist the screening attempt (COMPLETED or FAILED) for auditability.
        AiAnalysisRecord record = AiAnalysisRecord.fromScreeningResult(
                commonGenerator.uuid(),
                result,
                fileName,
                contentType,
                processingTimeMs
        );
        aiAnalysisRecordRepository.save(record);

        // Keep application status unchanged on AI failure so recruiters can retry later.
        if (result.status() == ScreeningStatus.FAILED) {
            log.warn("AI screening failed for application {}: {}. Status unchanged.",
                    applicationId, result.errorMessage());
            return result;
        }

        if (Boolean.TRUE.equals(result.passed())) {
            log.info("Application {} passed AI screening with score {}.",
                    applicationId, result.matchingScore());
            // Advance only from APPLIED to avoid regressing candidates already in later stages.
            if (application.status() == ApplicationStatus.APPLIED) {
                recruitmentApi.updateStatus(
                        applicationId,
                        ApplicationStatus.SCREENING,
                        result.matchingScore(),
                        "AI screening passed with score " + result.matchingScore() + "/100"
                );
            }
        } else {
            log.info("Application {} rejected by AI screening with score {}.",
                    applicationId, result.matchingScore());
            // Guard against redundant REJECTED transitions if screening is re-run. Any other state is rejected,
            // including SCREENING/INTERVIEW/OFFER on a manual re-run. HIRED cannot transition to REJECTED, so
            // there updateStatus throws InvalidStateTransitionException and the whole transaction (including
            // the AiAnalysisRecord saved above) rolls back.
            if (application.status() != ApplicationStatus.REJECTED) {
                recruitmentApi.updateStatus(
                        applicationId,
                        ApplicationStatus.REJECTED,
                        result.matchingScore(),
                        result.summary()
                );
            }
        }

        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public AiScreeningResult getScreeningResult(UUID applicationId) {
        log.info("Fetching screening report for application: {}", applicationId);
        log.debug("Querying screening repository for applicationId: {}", applicationId);
        return aiAnalysisRecordRepository
                // Scope to RESUME_SCREENING so vision document records do not shadow screening reports.
                .findTopByApplicationIdAndCategoryOrderByCreatedAtDesc(
                        applicationId,
                        AiAnalysisRecord.RESUME_SCREENING_CATEGORY
                )
                .map(AiAnalysisRecord::toScreeningResult)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Screening result not found for application: " + applicationId
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AiAnalysisHistoryItem> getAnalysisHistory(
            AiAnalysisStatus status,
            String contentType,
            Pageable pageable
    ) {
        log.info("Fetching AI analysis history: status={}, contentType={}, page={}",
                status, contentType, pageable);
        return aiAnalysisRecordRepository.findHistory(status, contentType, pageable)
                .map(AiAnalysisHistoryItem::fromRecord);
    }

    private String extractFileName(String resumeUrl) {
        if (resumeUrl == null || resumeUrl.isBlank()) {
            return DEFAULT_RESUME_FILE_NAME;
        }
        String sanitized = resumeUrl.trim();
        // Strip query strings from signed/download URLs before extracting filename and extension.
        int queryIdx = sanitized.indexOf('?');
        if (queryIdx >= 0) {
            sanitized = sanitized.substring(0, queryIdx);
        }
        int lastSlash = sanitized.lastIndexOf('/');
        String candidate = lastSlash >= 0 ? sanitized.substring(lastSlash + 1) : sanitized;
        return candidate.isBlank() ? DEFAULT_RESUME_FILE_NAME : candidate;
    }

    private String resolveContentType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return CONTENT_TYPE_PDF;
        }
        if (lower.endsWith(".docx")) {
            return CONTENT_TYPE_DOCX;
        }
        return CONTENT_TYPE_TEXT;
    }
}
