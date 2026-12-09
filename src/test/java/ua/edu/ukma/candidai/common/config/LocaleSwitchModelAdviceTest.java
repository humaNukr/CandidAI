package ua.edu.ukma.candidai.common.config;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ConcurrentModel;

import static org.assertj.core.api.Assertions.*;

class LocaleSwitchModelAdviceTest {

    private final LocaleSwitchModelAdvice advice = new LocaleSwitchModelAdvice();

    @Test
    void givenGetWithQueryParams_populateLocaleSwitchUrls_shouldPreserveParamsAndReplaceLang() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/interviews/new");
        request.addParameter("applicationId", "11111111-1111-1111-1111-111111111111");
        request.addParameter("lang", "en");
        ConcurrentModel model = new ConcurrentModel();

        advice.populateLocaleSwitchUrls(request, model);

        assertThat(model.getAttribute("langUrlUk"))
                .isEqualTo("/interviews/new?applicationId=11111111-1111-1111-1111-111111111111&lang=uk");
        assertThat(model.getAttribute("langUrlEn"))
                .isEqualTo("/interviews/new?applicationId=11111111-1111-1111-1111-111111111111&lang=en");
    }

    @Test
    void givenPostWithFormBody_populateLocaleSwitchUrls_shouldIgnoreBodyParamsAndKeepUrlQuery() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/interviews");
        request.setQueryString("applicationId=abc&lang=uk");
        request.addParameter("_csrf", "secret-token");
        request.addParameter("notes", "sensitive-form-input");
        ConcurrentModel model = new ConcurrentModel();

        advice.populateLocaleSwitchUrls(request, model);

        assertThat(model.getAttribute("langUrlUk")).isEqualTo("/interviews?applicationId=abc&lang=uk");
        assertThat(model.getAttribute("langUrlEn")).isEqualTo("/interviews?applicationId=abc&lang=en");
    }

    @Test
    void givenErrorDispatch_populateLocaleSwitchUrls_shouldFallbackToVacancies() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/unknown");
        ConcurrentModel model = new ConcurrentModel();

        advice.populateLocaleSwitchUrls(request, model);

        assertThat(model.getAttribute("langUrlUk")).isEqualTo("/vacancies?lang=uk");
        assertThat(model.getAttribute("langUrlEn")).isEqualTo("/vacancies?lang=en");
    }

    @Test
    void givenProtocolRelativePath_populateLocaleSwitchUrls_shouldCollapseLeadingSlashes() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "//evil.example/vacancies");
        ConcurrentModel model = new ConcurrentModel();

        advice.populateLocaleSwitchUrls(request, model);

        assertThat(model.getAttribute("langUrlUk")).isEqualTo("/evil.example/vacancies?lang=uk");
        assertThat(model.getAttribute("langUrlEn")).isEqualTo("/evil.example/vacancies?lang=en");
    }

    @Test
    void givenApiRequest_populateLocaleSwitchUrls_shouldSkipModelAttributes() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/vacancies");
        ConcurrentModel model = new ConcurrentModel();

        advice.populateLocaleSwitchUrls(request, model);

        assertThat(model.asMap()).isEmpty();
    }
}
