package ua.edu.ukma.candidai.assessment.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class ResumeFileValidatorTest {

    private static final int OVER_LIMIT_BYTES = (10 * 1024 * 1024) + 1;
    private static final String DOCX_MIME
            = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void givenValidPdfResume_validate_shouldProduceNoViolations() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "cv.pdf", MediaType.APPLICATION_PDF_VALUE, "pdf".getBytes()
        );

        Set<ConstraintViolation<ResumeHolder>> violations = validator.validate(new ResumeHolder(file));

        assertThat(violations).isEmpty();
    }

    @Test
    void givenValidDocxWithCharset_validate_shouldProduceNoViolations() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "cv.docx", DOCX_MIME + ";charset=UTF-8", "docx".getBytes()
        );

        Set<ConstraintViolation<ResumeHolder>> violations = validator.validate(new ResumeHolder(file));

        assertThat(violations).isEmpty();
    }

    @Test
    void givenEmptyOrOversizedOrUnsupported_validate_shouldFail() {
        MockMultipartFile empty = new MockMultipartFile("file", "a.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[0]);
        MockMultipartFile huge = new MockMultipartFile(
                "file", "big.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[OVER_LIMIT_BYTES]
        );
        MockMultipartFile blankMime = new MockMultipartFile("file", "cv.pdf", "   ", "pdf".getBytes());
        MockMultipartFile text = new MockMultipartFile("file", "cv.txt", MediaType.TEXT_PLAIN_VALUE, "txt".getBytes());

        assertThat(validator.validate(new ResumeHolder(empty)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Cannot upload empty file");
        assertThat(validator.validate(new ResumeHolder(huge)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("File size exceeds 10MB limit");
        assertThat(validator.validate(new ResumeHolder(blankMime)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Content type must not be null or blank");
        assertThat(validator.validate(new ResumeHolder(text)))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("Unsupported resume format: text/plain. Supported formats: PDF, DOCX");
    }

    private record ResumeHolder(@Valid @ValidResumeFile MultipartFile file) {
    }
}
