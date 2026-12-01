package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.web.multipart.MultipartFile;

public class ImageFileValidator implements ConstraintValidator<ValidImageFile, MultipartFile> {

    private static final long BYTES_IN_MB = 1024L * 1024L;

    private long maxSizeBytes;
    private Set<String> allowedTypes;
    private String allowedTypesText;

    @Override
    public void initialize(ValidImageFile constraintAnnotation) {
        this.maxSizeBytes = constraintAnnotation.maxSizeBytes();
        this.allowedTypes = Arrays.stream(constraintAnnotation.allowedTypes())
                .map(type -> type.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        this.allowedTypesText = String.join(", ", constraintAnnotation.allowedTypes());
    }

    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null || file.isEmpty()) {
            return failWithMessage(context, "Cannot analyze empty file");
        }
        if (file.getSize() > maxSizeBytes) {
            long maxMb = Math.max(1L, maxSizeBytes / BYTES_IN_MB);
            return failWithMessage(context, "File size exceeds " + maxMb + "MB limit");
        }

        String rawContentType = file.getContentType();
        if (rawContentType == null || rawContentType.isBlank()) {
            return failWithMessage(context, "Unsupported file format. Allowed formats: " + allowedTypesText);
        }

        int semicolonIndex = rawContentType.indexOf(';');
        String baseType = (semicolonIndex >= 0 ? rawContentType.substring(0, semicolonIndex) : rawContentType)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (!allowedTypes.contains(baseType)) {
            return failWithMessage(
                    context,
                    "Unsupported file format '" + baseType + "'. Allowed formats: " + allowedTypesText
            );
        }
        return true;
    }

    private boolean failWithMessage(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
