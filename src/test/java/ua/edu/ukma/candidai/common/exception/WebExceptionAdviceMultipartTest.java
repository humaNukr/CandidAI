package ua.edu.ukma.candidai.common.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.http.HttpMethod;

import static org.assertj.core.api.Assertions.assertThat;

class WebExceptionAdviceMultipartTest {

    private final WebExceptionAdvice advice = new WebExceptionAdvice();

    @Test
    @DisplayName("handleMultipart - oversize upload on /api returns 413 problem+json instead of an HTML page")
    void givenOversizeApiUpload_handleMultipart_shouldWriteProblemJson() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/resumes/upload");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = advice.handleMultipart(
                new MaxUploadSizeExceededException(12L * 1024 * 1024), request, new ConcurrentModel(), response);

        assertThat(view).isNull();
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString())
                .contains("\"status\":413")
                .contains("\"title\":\"Payload Too Large\"")
                .contains("\"instance\":\"/api/v1/resumes/upload\"")
                .contains("\"timestamp\"");
    }

    @Test
    @DisplayName("handleMultipart - malformed multipart on /api returns 400 problem+json, not 500")
    void givenMalformedApiMultipart_handleMultipart_shouldWriteBadRequestProblem() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/assessments/analyze-document");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = advice.handleMultipart(
                new MultipartException("Failed to parse multipart servlet request"),
                request, new ConcurrentModel(), response);

        assertThat(view).isNull();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"status\":400");
    }

    @Test
    @DisplayName("handleMultipart - oversize upload from a web form keeps the friendly HTML error view")
    void givenOversizeWebUpload_handleMultipart_shouldReturnClientErrorView() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/assessments/analyze");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ConcurrentModel model = new ConcurrentModel();

        String view = advice.handleMultipart(
                new MaxUploadSizeExceededException(12L * 1024 * 1024), request, model, response);

        assertThat(view).isEqualTo("error/4xx");
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(model.getAttribute("status")).isEqualTo(413);
    }

    @Test
    @DisplayName("handleNoResource - unknown web URL renders the friendly 404 view, not raw JSON")
    void givenUnknownWebUrl_handleNoResource_shouldRender404View() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/nonexistent-page");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = advice.handleNoResource(
                new NoResourceFoundException(HttpMethod.GET, "/nonexistent-page", "nonexistent-page"),
                request, new ConcurrentModel(), response);

        assertThat(view).isEqualTo("error/404");
    }

    @Test
    @DisplayName("handleNoResource - unknown /api URL returns 404 problem+json")
    void givenUnknownApiUrl_handleNoResource_shouldWriteProblemJson() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/nope");
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = advice.handleNoResource(
                new NoResourceFoundException(HttpMethod.GET, "/api/v1/nope", "api/v1/nope"),
                request, new ConcurrentModel(), response);

        assertThat(view).isNull();
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentAsString()).contains("\"status\":404");
    }
}
