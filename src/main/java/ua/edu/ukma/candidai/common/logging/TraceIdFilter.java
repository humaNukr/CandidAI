package ua.edu.ukma.candidai.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
// Run before Spring Security and other filters so all request logs and errors carry traceId.
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String ALT_TRACE_ID_HEADER = "X-Request-ID";
    public static final String TRACE_ID_MDC_KEY = "traceId";
    public static final String CLIENT_IP_MDC_KEY = "clientIp";
    private static final int MAX_TRACE_ID_LENGTH = 64;

    // Re-apply MDC on async dispatches so streaming/async threads retain trace correlation.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        String clientIp = request.getRemoteAddr();

        MDC.put(TRACE_ID_MDC_KEY, traceId);
        MDC.put(CLIENT_IP_MDC_KEY, clientIp != null ? clientIp : "UNKNOWN");
        response.setHeader(TRACE_ID_HEADER, traceId);

        // Always clear MDC keys in finally to prevent traceId/IP leakage across pooled threads.
        try {
            log.info("Processing HTTP request [{} {}] from IP [{}] (traceId={})",
                    request.getMethod(), request.getRequestURI(), clientIp, traceId);
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(CLIENT_IP_MDC_KEY);
            MDC.remove(TRACE_ID_MDC_KEY);
        }
    }

    // Precedence: X-Trace-Id -> X-Request-ID -> freshly generated UUID.
    private String resolveTraceId(HttpServletRequest request) {
        String traceId = sanitizeTraceId(request.getHeader(TRACE_ID_HEADER));
        if (traceId != null) {
            return traceId;
        }

        String altTraceId = sanitizeTraceId(request.getHeader(ALT_TRACE_ID_HEADER));
        if (altTraceId != null) {
            return altTraceId;
        }

        return UUID.randomUUID().toString();
    }

    private String sanitizeTraceId(String rawHeader) {
        if (rawHeader == null || rawHeader.isBlank()) {
            return null;
        }

        // Strip CR/LF and non-identifier characters to block log forging and header injection.
        String sanitized = rawHeader.replaceAll("[^a-zA-Z0-9_-]", "").trim();
        if (sanitized.isEmpty()) {
            return null;
        }

        if (sanitized.length() > MAX_TRACE_ID_LENGTH) {
            return sanitized.substring(0, MAX_TRACE_ID_LENGTH);
        }

        return sanitized;
    }
}
