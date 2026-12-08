package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.web.multipart.MultipartFile;

public class ImageFileValidator implements ConstraintValidator<ValidImageFile, MultipartFile> {

    private long maxSizeBytes;
    private Set<String> allowedTypes;

    @Override
    public void initialize(ValidImageFile constraintAnnotation) {
        this.maxSizeBytes = constraintAnnotation.maxSizeBytes();
        this.allowedTypes = Arrays.stream(constraintAnnotation.allowedTypes())
                .map(ImageFormat::extractBaseMimeType)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null || file.isEmpty()) {
            return failWithTemplate(context, "{assessment.validation.file.empty}");
        }
        // Enforce size limit before reading file bytes into memory.
        if (file.getSize() > maxSizeBytes) {
            return failWithTemplate(context, "{assessment.validation.file.size}");
        }

        byte[] header;
        try (InputStream inputStream = file.getInputStream()) {
            // Read only the magic-byte header rather than buffering the full upload.
            header = inputStream.readNBytes(ImageFormat.MAX_HEADER_BYTES);
        } catch (IOException ex) {
            return failWithTemplate(context, "{assessment.validation.file.unreadable}");
        }

        Optional<ImageFormat> detected = ImageFormat.detectFromBytes(header);
        // Verify actual file signature against allowed formats to block disguised non-images.
        if (detected.isEmpty() || !allowedTypes.contains(detected.get().getMimeType())) {
            return failWithTemplate(context, "{assessment.validation.file.format}");
        }

        String rawContentType = file.getContentType();
        // Allow missing or application/octet-stream Content-Type; fail if explicit header mismatches.
        if (!ImageFormat.isGenericOrUnspecifiedMimeType(rawContentType)) {
            Optional<ImageFormat> declared = ImageFormat.fromDeclaredMimeType(rawContentType);
            if (declared.isEmpty()) {
                return failWithTemplate(context, "{assessment.validation.file.format}");
            }
            if (declared.get() != detected.get()) {
                return failWithTemplate(context, "{assessment.validation.file.mismatch}");
            }
        }
        return true;
    }

    private boolean failWithTemplate(ConstraintValidatorContext context, String messageTemplate) {
        // Emit specific i18n message keys (empty, size, format, mismatch, unreadable) per failure.
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(messageTemplate).addConstraintViolation();
        return false;
    }
}
