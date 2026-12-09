package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintValidatorContext.ConstraintViolationBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.assessment.AssessmentTestResources.*;

@ExtendWith(MockitoExtension.class)
class ImageFileValidatorTest {

    @Mock
    private ConstraintValidatorContext context;

    @Mock
    private ConstraintViolationBuilder violationBuilder;

    private ImageFileValidator validator;

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        ValidImageFile annotation = ImageHolder.class
                .getDeclaredMethod("handle", MultipartFile.class)
                .getParameters()[0]
                .getAnnotation(ValidImageFile.class);
        validator = new ImageFileValidator();
        validator.initialize(annotation);
        // Lenient stubbing is shared across valid (0 calls) and invalid (7 calls) test cases.
        lenient().when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(violationBuilder);
    }

    @Test
    @DisplayName("isValid - should accept valid PNG, JPEG aliases, WEBP, and octet-stream with valid magic bytes")
    void givenValidImageFiles_isValid_shouldReturnTrue() {
        MockMultipartFile jpegWithParams = new MockMultipartFile(
                // Whitespace, uppercase, and MIME parameters must normalize before alias lookup.
                "file", "scan.jpg", " IMAGE/JPEG ; charset=UTF-8 ", SAMPLE_JPEG_BYTES
        );
        MockMultipartFile jpgAlias = new MockMultipartFile(
                "file", "scan.jpg", "image/jpg", SAMPLE_JPEG_BYTES
        );
        MockMultipartFile octetStreamPng = new MockMultipartFile(
                // Generic octet-stream defers entirely to magic-byte inspection.
                "file", "cert.png", MediaType.APPLICATION_OCTET_STREAM_VALUE, SAMPLE_PNG_BYTES
        );

        assertThat(validator.isValid(aValidPngFile(), context)).isTrue();
        assertThat(validator.isValid(jpegWithParams, context)).isTrue();
        assertThat(validator.isValid(jpgAlias, context)).isTrue();
        assertThat(validator.isValid(aValidWebpFile(), context)).isTrue();
        assertThat(validator.isValid(octetStreamPng, context)).isTrue();
    }

    @Test
    @DisplayName("isValid - should reject null, empty, oversized, corrupted, spoofed, and unreadable files")
    void givenInvalidFiles_isValid_shouldReturnFalseWithConstraintTemplates() throws IOException {
        MockMultipartFile disguisedText = new MockMultipartFile(
                "file", "fake.png", MediaType.IMAGE_PNG_VALUE, "not-an-image".getBytes(StandardCharsets.UTF_8)
        );
        MultipartFile unreadableFile = mock(MultipartFile.class);
        when(unreadableFile.isEmpty()).thenReturn(false);
        when(unreadableFile.getSize()).thenReturn((long) SAMPLE_PNG_BYTES.length);
        when(unreadableFile.getInputStream()).thenThrow(new IOException("Stream closed"));

        assertThat(validator.isValid(null, context)).isFalse();
        assertThat(validator.isValid(anEmptyPngFile(), context)).isFalse();
        assertThat(validator.isValid(anOversizedPngFile(), context)).isFalse();
        assertThat(validator.isValid(anUnsupportedPdfFile(), context)).isFalse();
        assertThat(validator.isValid(disguisedText, context)).isFalse();
        assertThat(validator.isValid(aSpoofedJpegAsPngFile(), context)).isFalse();
        assertThat(validator.isValid(unreadableFile, context)).isFalse();

        verify(context, times(2)).buildConstraintViolationWithTemplate("{assessment.validation.file.empty}");
        verify(context).buildConstraintViolationWithTemplate("{assessment.validation.file.size}");
        verify(context, times(2)).buildConstraintViolationWithTemplate("{assessment.validation.file.format}");
        verify(context).buildConstraintViolationWithTemplate("{assessment.validation.file.mismatch}");
        verify(context).buildConstraintViolationWithTemplate("{assessment.validation.file.unreadable}");
    }

    private static final class ImageHolder {
        @SuppressWarnings("unused")
        void handle(@ValidImageFile MultipartFile file) {
            // Intentionally empty: only the annotated parameter metadata is used by the tests.
        }
    }
}
