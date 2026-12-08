package ua.edu.ukma.candidai.common.security.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import ua.edu.ukma.candidai.common.util.CommonGenerator;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

// Writes RFC 9457 ProblemDetail directly because filter-chain 401 errors bypass @RestControllerAdvice.
@Component
@RequiredArgsConstructor
public class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;
    private final CommonGenerator commonGenerator;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED,
                "Для доступу до ресурсу потрібна валідна автентифікація."
        );
        problemDetail.setTitle("Автентифікація обов'язкова");
        problemDetail.setType(URI.create("https://candidai.ukma.edu.ua/errors/unauthorized"));
        problemDetail.setProperty("timestamp", commonGenerator.now().toString());
        problemDetail.setProperty("path", request.getRequestURI());

        // Correlate security rejections with request logs via TraceIdFilter's MDC entry.
        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            problemDetail.setProperty("traceId", traceId);
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problemDetail);
    }
}
