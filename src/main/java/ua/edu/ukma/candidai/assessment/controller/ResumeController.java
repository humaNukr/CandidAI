package ua.edu.ukma.candidai.assessment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.dto.UploadResumeResponse;
import ua.edu.ukma.candidai.assessment.service.ResumeService;
import ua.edu.ukma.candidai.assessment.validation.ValidResumeFile;

@Tag(name = "Assessments", description = "AI Candidate resume screening and assessment operations")
@Slf4j
@RestController
@RequestMapping("/api/v1/resumes")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resumeService;

    @Operation(summary = "Upload candidate resume", description = "Uploads and parses PDF/DOCX resume file")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resume uploaded and parsed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid file or exceeds 10MB limit",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('CANDIDATE', 'RECRUITER', 'ADMIN')")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResumeResponse> uploadResume(
            @RequestParam("file") @ValidResumeFile MultipartFile file
    ) {
        log.info("Received resume upload request: originalName={}, size={} bytes, contentType={}",
                file.getOriginalFilename(), file.getSize(), file.getContentType());
        return ResponseEntity.ok(resumeService.upload(file));
    }

    @Operation(summary = "Download candidate resume", description = "Downloads stored candidate resume file")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "File downloaded successfully"),
            @ApiResponse(responseCode = "404", description = "File not found",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PreAuthorize("hasAnyRole('TECH_LEAD', 'RECRUITER', 'ADMIN')")
    @GetMapping("/download/{fileName}")
    public ResponseEntity<Resource> downloadResume(@PathVariable String fileName) {
        log.info("Received resume download request for file: {}", fileName);
        ResumeService.ResumeFile file = resumeService.load(fileName);
        return ResponseEntity.ok()
                .contentType(file.mediaType())
                // Serve inline so browsers preview the resume rather than forcing a download.
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + file.resource().getFilename() + "\"")
                .body(file.resource());
    }
}
