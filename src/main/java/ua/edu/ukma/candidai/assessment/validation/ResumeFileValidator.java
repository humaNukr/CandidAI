package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

public class ResumeFileValidator implements ConstraintValidator<ValidResumeFile, MultipartFile> {

    private static final String DOCX_MIME_TYPE
            = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            MediaType.APPLICATION_PDF_VALUE,
            DOCX_MIME_TYPE
    );

    private long maxSizeBytes;

    @Override
    public void initialize(ValidResumeFile constraintAnnotation) {
        this.maxSizeBytes = constraintAnnotation.maxSizeBytes();
    }

    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null || file.isEmpty()) {
            return fail(context, "Cannot upload empty file");
        }
        if (file.getSize() > maxSizeBytes) {
            return fail(context, "File size exceeds 10MB limit");
        }
        String rawContentType = file.getContentType();
        if (rawContentType == null || rawContentType.isBlank()) {
            return fail(context, "Content type must not be null or blank");
        }
        String baseMimeType = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(baseMimeType)) {
            return fail(context, "Unsupported resume format: " + rawContentType + ". Supported formats: PDF, DOCX");
        }
        return true;
    }

    private static boolean fail(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
