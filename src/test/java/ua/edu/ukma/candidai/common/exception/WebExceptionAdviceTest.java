package ua.edu.ukma.candidai.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class WebExceptionAdviceTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FailingWebController())
                .setControllerAdvice(new WebExceptionAdvice())
                .build();
    }

    @Test
    @DisplayName("ResourceNotFoundException should render the 404 page")
    void givenMissingResource_shouldRender404Page() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"))
                .andExpect(model().attribute("errorMessage", "Vacancy not found"));
    }

    @Test
    @DisplayName("Malformed UUID parameter should render the 404 page")
    void givenMalformedUuid_shouldRender404Page() throws Exception {
        mockMvc.perform(get("/test/by-id").param("id", "not-a-uuid"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @DisplayName("DuplicateResourceException should render the 4xx page with 409 status")
    void givenDuplicate_shouldRenderConflictPage() throws Exception {
        mockMvc.perform(get("/test/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(view().name("error/4xx"))
                .andExpect(model().attribute("status", 409));
    }

    @Test
    @DisplayName("DataIntegrityViolationException should render the 4xx page with 409 status")
    void givenDataIntegrityViolation_shouldRenderConflictPage() throws Exception {
        mockMvc.perform(get("/test/integrity"))
                .andExpect(status().isConflict())
                .andExpect(view().name("error/4xx"));
    }

    @Test
    @DisplayName("OptimisticLockingFailureException should render the 4xx page with 409 status")
    void givenOptimisticLockingFailure_shouldRenderConflictPage() throws Exception {
        mockMvc.perform(get("/test/optimistic-lock"))
                .andExpect(status().isConflict())
                .andExpect(view().name("error/4xx"))
                .andExpect(model().attribute("status", 409));
    }

    @Test
    @DisplayName("InvalidStateTransitionException should render the 4xx page with 422 status")
    void givenInvalidTransition_shouldRenderUnprocessablePage() throws Exception {
        mockMvc.perform(get("/test/transition"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(view().name("error/4xx"))
                .andExpect(model().attribute("status", 422));
    }

    @Test
    @DisplayName("IllegalArgumentException should render the 4xx page with 400 status")
    void givenIllegalArgument_shouldRenderBadRequestPage() throws Exception {
        mockMvc.perform(get("/test/illegal"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("error/4xx"))
                .andExpect(model().attribute("status", 400));
    }

    @Test
    @DisplayName("MaxUploadSizeExceededException should render the 4xx page with 413 status")
    void givenOversizedUpload_handleMaxUploadSize_shouldRenderContentTooLargePage() throws Exception {
        mockMvc.perform(get("/test/max-upload-size"))
                .andExpect(status().isContentTooLarge())
                .andExpect(view().name("error/4xx"))
                .andExpect(model().attribute("status", 413));
    }

    @Controller
    static class FailingWebController {

        @GetMapping("/test/not-found")
        String notFound() {
            throw new ResourceNotFoundException("Vacancy not found");
        }

        @GetMapping("/test/by-id")
        String byId(@RequestParam UUID id) {
            return "view-" + id;
        }

        @GetMapping("/test/duplicate")
        String duplicate() {
            throw new DuplicateResourceException("Already exists");
        }

        @GetMapping("/test/integrity")
        String integrity() {
            throw new DataIntegrityViolationException("unique violation");
        }

        @GetMapping("/test/optimistic-lock")
        String optimisticLock() {
            throw new OptimisticLockingFailureException("concurrent update");
        }

        @GetMapping("/test/transition")
        String transition() {
            throw new InvalidStateTransitionException("Cannot move from HIRED to APPLIED");
        }

        @GetMapping("/test/illegal")
        String illegal() {
            throw new IllegalArgumentException("Bad filter");
        }

        @GetMapping("/test/max-upload-size")
        String maxUploadSize() {
            throw new MaxUploadSizeExceededException(10_485_760L);
        }
    }
}
