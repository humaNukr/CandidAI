package ua.edu.ukma.candidai.assessment;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ua.edu.ukma.candidai.assessment.dto.AiAnalysisHistoryItem;
import ua.edu.ukma.candidai.assessment.dto.AiScreeningResult;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisPayload;
import ua.edu.ukma.candidai.assessment.dto.DocumentAnalysisResult;
import ua.edu.ukma.candidai.assessment.dto.ScreeningStatus;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisRecord;
import ua.edu.ukma.candidai.assessment.model.AiAnalysisStatus;

public final class AssessmentTestResources {

    public static final UUID SAMPLE_RECORD_ID = UUID.fromString("00000000-0000-0000-0000-000000000201");
    public static final UUID SAMPLE_APP_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final UUID SAMPLE_VACANCY_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    public static final Instant FIXED_TIME = Instant.parse("2026-12-01T10:30:00Z");
    public static final int SAMPLE_VISION_SCORE = 91;
    public static final long SAMPLE_PROCESSING_TIME_MS = 420L;
    public static final int OVERSIZED_BYTES_LENGTH = (10 * 1024 * 1024) + 1;
    public static final String UNSUPPORTED_PDF_ERROR
            = "Непідтримуваний або пошкоджений формат зображення. Дозволені формати: image/png, image/jpeg, image/webp";
    public static final String CONTENT_MISMATCH_ERROR
            = "Вміст файлу не відповідає задекларованому формату зображення";
    public static final String FILE_TOO_LARGE_ERROR = "Розмір файлу перевищує ліміт у 10 МБ";
    public static final byte[] SAMPLE_PNG_BYTES = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
    };
    public static final byte[] SAMPLE_JPEG_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    public static final byte[] SAMPLE_WEBP_BYTES = {
            0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50
    };
    public static final byte[] SAMPLE_PDF_BYTES = "%PDF-1.4\n".getBytes(StandardCharsets.UTF_8);

    private AssessmentTestResources() {
    }

    public static MockMultipartFile aValidPngFile() {
        return new MockMultipartFile(
                "file",
                "aws-certificate.png",
                MediaType.IMAGE_PNG_VALUE,
                SAMPLE_PNG_BYTES
        );
    }

    public static MockMultipartFile aValidJpegFile() {
        return new MockMultipartFile(
                "file",
                "diploma-scan.jpg",
                MediaType.IMAGE_JPEG_VALUE,
                SAMPLE_JPEG_BYTES
        );
    }

    public static MockMultipartFile aValidWebpFile() {
        return new MockMultipartFile(
                "file",
                "portfolio.webp",
                "image/webp",
                SAMPLE_WEBP_BYTES
        );
    }

    public static MockMultipartFile anOversizedPngFile() {
        byte[] bytes = new byte[OVERSIZED_BYTES_LENGTH];
        System.arraycopy(SAMPLE_PNG_BYTES, 0, bytes, 0, SAMPLE_PNG_BYTES.length);
        return new MockMultipartFile(
                "file",
                "too-large.png",
                MediaType.IMAGE_PNG_VALUE,
                bytes
        );
    }

    public static MockMultipartFile anEmptyPngFile() {
        return new MockMultipartFile(
                "file",
                "empty.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[0]
        );
    }

    public static MockMultipartFile anUnsupportedPdfFile() {
        return new MockMultipartFile(
                "file",
                "resume.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                SAMPLE_PDF_BYTES
        );
    }

    public static MockMultipartFile aSpoofedJpegAsPngFile() {
        return new MockMultipartFile(
                "file",
                "spoofed.png",
                MediaType.IMAGE_PNG_VALUE,
                SAMPLE_JPEG_BYTES
        );
    }

    public static String aValidVisionPayloadJson() {
        return """
                {
                  "documentCategory": "CERTIFICATE",
                  "matchingScore": 91,
                  "summary": "Verified AWS Certified Solutions Architect credential matching backend cloud needs.",
                  "keySkills": ["AWS", "Spring AI", "PostgreSQL"],
                  "recommendation": "PROCEED_TO_INTERVIEW",
                  "fallback": false
                }
                """;
    }

    public static DocumentAnalysisPayload aCompletedDocumentPayload() {
        return new DocumentAnalysisPayload(
                "CERTIFICATE",
                SAMPLE_VISION_SCORE,
                "Verified AWS Certified Solutions Architect credential matching backend cloud needs.",
                List.of("AWS", "Spring AI", "PostgreSQL"),
                "PROCEED_TO_INTERVIEW",
                false
        );
    }

    public static DocumentAnalysisResult aCompletedDocumentResult() {
        return new DocumentAnalysisResult(
                SAMPLE_RECORD_ID,
                null,
                null,
                "aws-certificate.png",
                MediaType.IMAGE_PNG_VALUE,
                AiAnalysisStatus.COMPLETED,
                aCompletedDocumentPayload(),
                null,
                SAMPLE_PROCESSING_TIME_MS,
                FIXED_TIME
        );
    }

    public static DocumentAnalysisResult aFallbackDocumentResult(String fileName, String contentType, String errorMsg) {
        return new DocumentAnalysisResult(
                SAMPLE_RECORD_ID,
                null,
                null,
                fileName,
                contentType,
                AiAnalysisStatus.FALLBACK,
                DocumentAnalysisPayload.createFallback(),
                errorMsg,
                SAMPLE_PROCESSING_TIME_MS,
                FIXED_TIME
        );
    }

    public static AiAnalysisHistoryItem aVisionHistoryItem() {
        return new AiAnalysisHistoryItem(
                SAMPLE_RECORD_ID,
                null,
                null,
                "aws-certificate.png",
                MediaType.IMAGE_PNG_VALUE,
                AiAnalysisStatus.COMPLETED,
                SAMPLE_VISION_SCORE,
                true,
                "Verified AWS Certified Solutions Architect credential matching backend cloud needs.",
                "CERTIFICATE",
                "PROCEED_TO_INTERVIEW",
                List.of(),
                List.of(),
                List.of(),
                List.of("AWS", "Spring AI", "PostgreSQL"),
                null,
                SAMPLE_PROCESSING_TIME_MS,
                FIXED_TIME
        );
    }

    public static AiAnalysisRecord anExpectedCompletedVisionRecord() {
        return AiAnalysisRecord.builder()
                .id(SAMPLE_RECORD_ID)
                .fileName("aws-certificate.png")
                .contentType(MediaType.IMAGE_PNG_VALUE)
                .status(AiAnalysisStatus.COMPLETED)
                .matchingScore(SAMPLE_VISION_SCORE)
                .passed(true)
                .summary("Verified AWS Certified Solutions Architect credential matching backend cloud needs.")
                .category("CERTIFICATE")
                .recommendation("PROCEED_TO_INTERVIEW")
                .strengths(List.of())
                .weaknesses(List.of())
                .suggestedQuestions(List.of())
                .extractedHighlights(List.of("AWS", "Spring AI", "PostgreSQL"))
                .processingTimeMs(SAMPLE_PROCESSING_TIME_MS)
                .createdAt(FIXED_TIME)
                .build();
    }

    public static AiAnalysisRecord anExpectedFallbackVisionRecord(
            String fileName,
            String contentType,
            String errorMessage
    ) {
        DocumentAnalysisPayload fallback = DocumentAnalysisPayload.createFallback();
        return AiAnalysisRecord.builder()
                .id(SAMPLE_RECORD_ID)
                .fileName(fileName)
                .contentType(contentType)
                .status(AiAnalysisStatus.FALLBACK)
                .matchingScore(fallback.matchingScore())
                .passed(false)
                .summary(fallback.summary())
                .category(fallback.documentCategory())
                .recommendation(fallback.recommendation())
                .strengths(List.of())
                .weaknesses(List.of())
                .suggestedQuestions(List.of())
                .extractedHighlights(List.of())
                .errorMessage(errorMessage)
                .processingTimeMs(SAMPLE_PROCESSING_TIME_MS)
                .createdAt(FIXED_TIME)
                .build();
    }

    public static AiScreeningResult aCompletedScreeningResult() {
        return new AiScreeningResult(
                SAMPLE_APP_ID,
                SAMPLE_VACANCY_ID,
                ScreeningStatus.COMPLETED,
                SAMPLE_VISION_SCORE,
                true,
                "Strong Java and Spring Boot match",
                List.of("Java 25", "Spring Boot"),
                List.of(),
                List.of("Describe Spring Modulith boundaries"),
                null,
                FIXED_TIME
        );
    }

    public static ProblemDetail expectedBadRequestProblemDetail(String detail, String instancePath) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problemDetail.setTitle("Bad Request");
        problemDetail.setType(URI.create("https://candidai.ukma.edu.ua/errors/bad-request"));
        problemDetail.setInstance(URI.create(instancePath));
        problemDetail.setProperty("timestamp", FIXED_TIME);
        return problemDetail;
    }

    public static ProblemDetail expectedValidationProblemDetail(Map<String, String> errors, String instancePath) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Input validation failed"
        );
        problemDetail.setTitle("Validation Error");
        problemDetail.setType(URI.create("https://candidai.ukma.edu.ua/errors/validation"));
        problemDetail.setInstance(URI.create(instancePath));
        problemDetail.setProperty("errors", errors);
        problemDetail.setProperty("timestamp", FIXED_TIME);
        return problemDetail;
    }

    public static ProblemDetail expectedNotFoundProblemDetail(String detail, String instancePath) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, detail);
        problemDetail.setTitle("Resource Not Found");
        problemDetail.setType(URI.create("https://candidai.ukma.edu.ua/errors/not-found"));
        problemDetail.setInstance(URI.create(instancePath));
        problemDetail.setProperty("timestamp", FIXED_TIME);
        return problemDetail;
    }

    public static <T> T parseResponse(ObjectMapper objectMapper, MvcResult result, Class<T> clazz) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), clazz);
    }

    public static ProblemDetail parseProblemDetail(ObjectMapper objectMapper, MvcResult result) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), ProblemDetail.class);
    }

    public static <T> List<T> parsePagedContent(
            ObjectMapper objectMapper,
            MvcResult result,
            Class<T> elementType
    ) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode contentNode = root.get("content");
        return objectMapper.treeToValue(
                contentNode,
                objectMapper.getTypeFactory().constructCollectionType(List.class, elementType)
        );
    }

    public static long parseTotalElements(ObjectMapper objectMapper, MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode pageNode = root.get("page");
        if (pageNode != null && pageNode.has("totalElements")) {
            return pageNode.get("totalElements").asLong();
        }
        return root.get("totalElements").asLong();
    }
}
