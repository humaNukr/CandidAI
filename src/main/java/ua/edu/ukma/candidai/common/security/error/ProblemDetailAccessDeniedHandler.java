package ua.edu.ukma.candidai.common.security.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import ua.edu.ukma.candidai.common.util.CommonGenerator;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

// Writes RFC 9457 ProblemDetail directly because filter-chain 403 errors bypass @RestControllerAdvice.
@Component
@RequiredArgsConstructor
public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;
    private final CommonGenerator commonGenerator;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                "Недостатньо прав для виконання цієї операції."
        );
        problemDetail.setTitle("Доступ заборонено");
        problemDetail.setType(URI.create("https://candidai.ukma.edu.ua/errors/forbidden"));
        problemDetail.setProperty("timestamp", commonGenerator.now().toString());
        problemDetail.setProperty("path", request.getRequestURI());

        // Correlate security rejections with request logs via TraceIdFilter's MDC entry.
        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            problemDetail.setProperty("traceId", traceId);
        }

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problemDetail);
    }
}
