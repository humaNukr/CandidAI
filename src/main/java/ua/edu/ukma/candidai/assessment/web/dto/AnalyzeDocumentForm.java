package ua.edu.ukma.candidai.assessment.web.dto;

import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.candidai.assessment.validation.ValidImageFile;

public record AnalyzeDocumentForm(
        @ValidImageFile
        MultipartFile file
) {
}
