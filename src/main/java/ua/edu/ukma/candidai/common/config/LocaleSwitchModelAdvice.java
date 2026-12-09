package ua.edu.ukma.candidai.common.config;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Exposes locale switcher URLs ({@code langUrlUk}, {@code langUrlEn}) that preserve active query parameters
 * while avoiding POST body parameters and Servlet {@code /error} dispatch targets.
 */
@ControllerAdvice
public class LocaleSwitchModelAdvice {

    private static final String DEFAULT_ERROR_LANG_BASE = "/vacancies";

    @ModelAttribute
    public void populateLocaleSwitchUrls(HttpServletRequest request, Model model) {
        String uri = request.getRequestURI();
        if (uri == null || uri.startsWith("/api/") || uri.startsWith("/actuator/")
                || uri.startsWith("/v3/") || uri.startsWith("/swagger-ui")) {
            return;
        }
        // Servlet error dispatches resolve requestURI to /error; fall back to /vacancies instead.
        if (request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) != null || "/error".equals(uri)) {
            model.addAttribute("langUrlUk", DEFAULT_ERROR_LANG_BASE + "?lang=uk");
            model.addAttribute("langUrlEn", DEFAULT_ERROR_LANG_BASE + "?lang=en");
            return;
        }
        String baseUri = normalizeSameOriginPath(uri);
        model.addAttribute("langUrlUk", buildLangUrl(request, baseUri, "uk"));
        model.addAttribute("langUrlEn", buildLangUrl(request, baseUri, "en"));
    }

    private static String normalizeSameOriginPath(String uri) {
        if (uri.isEmpty()) {
            return "/";
        }
        // Strip extra leading slashes so generated hrefs stay same-origin paths rather than protocol-relative URLs.
        String normalized = uri;
        while (normalized.startsWith("//")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private static String buildLangUrl(HttpServletRequest request, String uri, String lang) {
        StringJoiner query = new StringJoiner("&");
        if (HttpMethod.GET.matches(request.getMethod())) {
            appendDecodedQueryParameters(request.getParameterMap(), query);
        } else {
            // For non-GET requests (e.g. POST validation re-renders), keep only URL query params, not form body.
            appendRawQueryWithoutLang(request.getQueryString(), query);
        }
        query.add("lang=" + encode(lang));
        return uri + "?" + query;
    }

    private static void appendDecodedQueryParameters(Map<String, String[]> parameterMap, StringJoiner query) {
        for (Map.Entry<String, String[]> entry : parameterMap.entrySet()) {
            if ("lang".equals(entry.getKey()) || entry.getValue() == null) {
                continue;
            }
            for (String value : entry.getValue()) {
                query.add(encode(entry.getKey()) + "=" + encode(value));
            }
        }
    }

    private static void appendRawQueryWithoutLang(String rawQuery, StringJoiner query) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return;
        }
        for (String pair : rawQuery.split("&")) {
            if (!pair.isEmpty() && !"lang".equals(pair) && !pair.startsWith("lang=")) {
                query.add(pair);
            }
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
