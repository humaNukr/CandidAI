package ua.edu.ukma.candidai.assessment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.assessment.service.DocumentVisionAnalysisService;

@Tag(name = "Assessments", description = "AI Candidate resume screening and assessment operations")
@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AssessmentController {

    private static final long MAX_DOCUMENT_SIZE_BYTES = 10L * 1024 * 1024;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of(
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_JPEG_VALUE,
            "image/webp"
    );

    private final AssessmentService assessmentService;
    private final DocumentVisionAnalysisService documentVisionAnalysisService;

    @Operation(summary = "Get screening result", description = "Retrieves AI evaluation report for candidate")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Screening report retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Screening result or application not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    @GetMapping("/applications/{id}/screening")
    public AiScreeningResult getScreeningResult(@PathVariable UUID id) {
        log.info("Received request to fetch screening report for application: {}", id);
        return assessmentService.getScreeningResult(id);
    }

    @Operation(summary = "Trigger AI screening", description = "Executes automated AI screening of candidate resume")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Screening completed successfully"),
            @ApiResponse(responseCode = "404", description = "Application not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    @PostMapping("/applications/{id}/screening")
    public AiScreeningResult triggerScreening(@PathVariable UUID id) {
        log.info("Received request to manually trigger screening for application: {}", id);
        return assessmentService.executeScreening(id);
    }

    @Operation(
            summary = "Analyze candidate document image",
            description = "Analyzes an uploaded image (PNG, JPEG, WEBP) with multimodal Spring AI "
                    + "and persists the structured result or deterministic fallback"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Document analyzed (or fallback recorded) successfully"),
            @ApiResponse(responseCode = "400", description = "Empty file, size > 10MB, or unsupported MIME type",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    @PostMapping(value = "/assessments/analyze-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DocumentAnalysisResult analyzeDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "applicationId", required = false) UUID applicationId,
            @RequestParam(value = "vacancyId", required = false) UUID vacancyId,
            @RequestParam(value = "context", required = false) String context
    ) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Cannot analyze empty file");
        }
        if (file.getSize() > MAX_DOCUMENT_SIZE_BYTES) {
            throw new IllegalArgumentException("File size exceeds 10MB limit");
        }

        String normalizedContentType = normalizeAndValidateImageContentType(file.getContentType());
        MimeType mimeType = MimeTypeUtils.parseMimeType(normalizedContentType);

        log.info("Received multimodal document analysis request: fileName={}, contentType={}, size={} bytes",
                file.getOriginalFilename(), normalizedContentType, file.getSize());

        return documentVisionAnalysisService.analyzeDocument(
                new ByteArrayResource(file.getBytes()),
                mimeType,
                file.getOriginalFilename(),
                applicationId,
                vacancyId,
                context
        );
    }

    @Operation(
            summary = "Get AI analysis history",
            description = "Retrieves paginated history of AI screening and document analyses from PostgreSQL"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Analysis history retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid filter or pagination parameter",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('RECRUITER', 'ADMIN')")
    @GetMapping("/assessments/history")
    public Page<AiAnalysisHistoryItem> getAnalysisHistory(
            @RequestParam(required = false) AiAnalysisStatus status,
            @RequestParam(required = false) String contentType,
            @ParameterObject
            @PageableDefault(size = DEFAULT_PAGE_SIZE, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        String normalizedContentType = (contentType != null && !contentType.isBlank())
                ? contentType.trim().toLowerCase(Locale.ROOT)
                : null;
        return assessmentService.getAnalysisHistory(status, normalizedContentType, pageable);
    }

    private String normalizeAndValidateImageContentType(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            throw new IllegalArgumentException(
                    "Unsupported file format. Allowed formats: image/png, image/jpeg, image/webp"
            );
        }
        String baseType = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_IMAGE_CONTENT_TYPES.contains(baseType)) {
            throw new IllegalArgumentException(
                    "Unsupported file format '" + baseType + "'. Allowed formats: image/png, image/jpeg, image/webp"
            );
        }
        return baseType;
    }
}
