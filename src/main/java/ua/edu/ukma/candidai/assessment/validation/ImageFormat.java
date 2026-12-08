package ua.edu.ukma.candidai.assessment.validation;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

@Getter
@RequiredArgsConstructor
public enum ImageFormat {

    PNG("image/png", MimeTypeUtils.IMAGE_PNG),
    JPEG("image/jpeg", MimeTypeUtils.IMAGE_JPEG),
    WEBP("image/webp", MimeTypeUtils.parseMimeType("image/webp"));

    // 12 bytes covers PNG (8), JPEG (3), and RIFF+WEBP (bytes 0..3 and 8..11).
    static final int MAX_HEADER_BYTES = 12;
    private static final int WEBP_SIGNATURE_OFFSET = 8;
    private static final String GENERIC_OCTET_STREAM = "application/octet-stream";

    private static final byte[] PNG_MAGIC = {
            (byte) 0x89, (byte) 0x50, (byte) 0x4E, (byte) 0x47,
            (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
    };
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] RIFF_MAGIC = {(byte) 0x52, (byte) 0x49, (byte) 0x46, (byte) 0x46};
    private static final byte[] WEBP_MAGIC = {(byte) 0x57, (byte) 0x45, (byte) 0x42, (byte) 0x50};

    // Map legacy/browser JPEG MIME aliases (jpg, pjpeg) to canonical image/jpeg.
    private static final Map<String, ImageFormat> DECLARED_ALIASES = Map.of(
            PNG.mimeType, PNG,
            JPEG.mimeType, JPEG,
            "image/jpg", JPEG,
            "image/pjpeg", JPEG,
            WEBP.mimeType, WEBP
    );

    private final String mimeType;
    private final MimeType springMimeType;

    public static String extractBaseMimeType(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return null;
        }
        // Strip parameters like "; charset=UTF-8" before comparing MIME types.
        int semicolonIndex = rawContentType.indexOf(';');
        String baseType = (semicolonIndex >= 0 ? rawContentType.substring(0, semicolonIndex) : rawContentType)
                .trim()
                .toLowerCase(Locale.ROOT);
        return baseType.isEmpty() ? null : baseType;
    }

    public static boolean isGenericOrUnspecifiedMimeType(String rawContentType) {
        // Clients/curl often send octet-stream or omit Content-Type; rely on magic bytes then.
        String baseType = extractBaseMimeType(rawContentType);
        return baseType == null || GENERIC_OCTET_STREAM.equals(baseType);
    }

    public static Optional<ImageFormat> fromDeclaredMimeType(String rawContentType) {
        String baseType = extractBaseMimeType(rawContentType);
        if (baseType == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(DECLARED_ALIASES.get(baseType));
    }

    public static Optional<ImageFormat> detectFromBytes(byte[] header) {
        if (matchesAt(header, 0, PNG_MAGIC)) {
            return Optional.of(PNG);
        }
        if (matchesAt(header, 0, JPEG_MAGIC)) {
            return Optional.of(JPEG);
        }
        if (matchesAt(header, 0, RIFF_MAGIC) && matchesAt(header, WEBP_SIGNATURE_OFFSET, WEBP_MAGIC)) {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    public static ImageFormat resolve(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Image file must not be empty");
        }
        byte[] header;
        try (InputStream inputStream = file.getInputStream()) {
            header = inputStream.readNBytes(MAX_HEADER_BYTES);
        }
        ImageFormat detected = detectFromBytes(header)
                .orElseThrow(() -> new IllegalArgumentException("Unsupported or invalid image file content"));

        // Reject explicit non-generic MIME types that contradict the actual binary file header.
        String rawContentType = file.getContentType();
        if (!isGenericOrUnspecifiedMimeType(rawContentType)) {
            ImageFormat declared = fromDeclaredMimeType(rawContentType)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Unsupported image content type: " + extractBaseMimeType(rawContentType)
                    ));
            if (declared != detected) {
                throw new IllegalArgumentException(
                        "File content (" + detected.mimeType + ") does not match declared Content-Type ("
                                + extractBaseMimeType(rawContentType) + ")"
                );
            }
        }
        return detected;
    }

    private static boolean matchesAt(byte[] header, int offset, byte[] magic) {
        if (header == null || header.length < offset + magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (header[offset + i] != magic[i]) {
                return false;
            }
        }
        return true;
    }
}
