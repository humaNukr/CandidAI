package ua.edu.ukma.candidai.common.security.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Establishes a stateful Spring Security browser session after programmatic signup
 * and resolves any pre-login SavedRequest redirect target.
 */
public interface WebSessionAuthenticator {

    String authenticateAndResolveRedirect(
            String email,
            String rawPassword,
            HttpServletRequest request,
            HttpServletResponse response,
            String defaultTargetUrl
    );
}
