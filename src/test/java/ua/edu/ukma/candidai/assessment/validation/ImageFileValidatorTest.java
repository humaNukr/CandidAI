package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintValidatorContext.ConstraintViolationBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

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
                .getDeclaredMethod("handle", org.springframework.web.multipart.MultipartFile.class)
                .getParameters()[0]
                .getAnnotation(ValidImageFile.class);
        validator = new ImageFileValidator();
        validator.initialize(annotation);
        lenient().when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(violationBuilder);
    }

    @Test
    @DisplayName("isValid - should accept PNG, uppercase JPEG with parameters, and WEBP")
    void givenValidImageFiles_isValid_shouldReturnTrue() {
        MockMultipartFile jpegWithParams = new MockMultipartFile(
                "file",
                "scan.jpg",
                " IMAGE/JPEG ; charset=UTF-8 ",
                SAMPLE_IMAGE_BYTES
        );

        assertThat(validator.isValid(aValidPngFile(), context)).isTrue();
        assertThat(validator.isValid(jpegWithParams, context)).isTrue();
        assertThat(validator.isValid(aValidWebpFile(), context)).isTrue();
    }

    @Test
    @DisplayName("isValid - should reject null, empty, oversized, and unsupported files")
    void givenInvalidFiles_isValid_shouldReturnFalseWithConstraintMessage() {
        assertThat(validator.isValid(null, context)).isFalse();
        assertThat(validator.isValid(anEmptyPngFile(), context)).isFalse();
        assertThat(validator.isValid(anOversizedPngFile(), context)).isFalse();
        assertThat(validator.isValid(anUnsupportedPdfFile(), context)).isFalse();

        verify(context).buildConstraintViolationWithTemplate("File size exceeds 10MB limit");
        verify(context).buildConstraintViolationWithTemplate(
                "Unsupported file format 'application/pdf'. Allowed formats: image/png, image/jpeg, image/webp"
        );
    }

    private static final class ImageHolder {
        @SuppressWarnings("unused")
        void handle(@ValidImageFile org.springframework.web.multipart.MultipartFile file) {
        }
    }
}
