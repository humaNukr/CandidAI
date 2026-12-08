package ua.edu.ukma.candidai.assessment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.dto.UploadResumeResponse;
import ua.edu.ukma.candidai.assessment.service.parser.ResumeParsingService;
import ua.edu.ukma.candidai.common.storage.FileStorageService;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Validates, parses and stores uploaded resume files and resolves them for download.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeService {

    public static final String DOWNLOAD_PATH = "/api/v1/resumes/download/";
    static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final int PREVIEW_LENGTH = 300;
    private static final MediaType DOCX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private final FileStorageService fileStorageService;
    private final ResumeParsingService resumeParsingService;

    public UploadResumeResponse upload(MultipartFile file) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Cannot upload empty file");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("File size exceeds 10MB limit");
        }

        // Parse before storing to reject corrupted or unsupported PDF/DOCX uploads early.
        String extractedText = parse(file);
        String storedFileName = fileStorageService.storeFile(file);
        log.info("Resume uploaded and parsed: storedName={}, size={} bytes", storedFileName, file.getSize());

        return new UploadResumeResponse(
                storedFileName,
                DOWNLOAD_PATH + storedFileName,
                file.getContentType(),
                file.getSize(),
                preview(extractedText)
        );
    }

    public ResumeFile load(String fileName) {
        Resource resource = fileStorageService.loadFileAsResource(fileName);
        MediaType mediaType = fileName.toLowerCase(Locale.ROOT).endsWith(".docx")
                ? DOCX_MEDIA_TYPE
                : MediaType.APPLICATION_PDF;
        return new ResumeFile(resource, mediaType);
    }

    private String parse(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            return resumeParsingService.parse(inputStream, file.getContentType());
        } catch (IOException ex) {
            throw new IllegalArgumentException("Uploaded file could not be read", ex);
        }
    }

    private static String preview(String text) {
        return text.length() > PREVIEW_LENGTH ? text.substring(0, PREVIEW_LENGTH) + "..." : text;
    }

    public record ResumeFile(Resource resource, MediaType mediaType) {
    }
}
