package ua.edu.ukma.candidai.user.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;
import ua.edu.ukma.candidai.common.security.web.WebSessionAuthenticator;
import ua.edu.ukma.candidai.user.service.UserService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_EMAIL;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_FULL_NAME;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_PASSWORD;

@WebMvcTest(controllers = RegistrationWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class RegistrationWebControllerTest {

    private static final String REGISTER_URL = "/register";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WebSessionAuthenticator webSessionAuthenticator;

    @Test
    @DisplayName("showRegisterForm - should render registration view for anonymous user")
    @WithAnonymousUser
    void givenAnonymousUser_showRegisterForm_shouldRenderRegisterView() throws Exception {
        mockMvc.perform(get(REGISTER_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeExists("form"));
    }

    @Test
    @DisplayName("showRegisterForm - should redirect already authenticated user to /vacancies")
    @WithMockUser(username = DEFAULT_EMAIL, roles = "CANDIDATE")
    void givenAuthenticatedUser_showRegisterForm_shouldRedirectToVacancies() throws Exception {
        mockMvc.perform(get(REGISTER_URL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/vacancies"));
    }

    @Test
    @DisplayName("register - should return 422 with field errors when form validation or confirmation fails")
    @WithAnonymousUser
    void givenInvalidRegisterForm_register_shouldReturn422WithFieldErrors() throws Exception {
        mockMvc.perform(post(REGISTER_URL)
                        .param("fullName", " ")
                        .param("email", "not-an-email")
                        .param("password", "short")
                        .param("confirmPassword", "different"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors(
                        "form", "fullName", "email", "password", "confirmPassword"
                ));

        verify(userService, never()).registerCandidate(any(), any(), any());
    }

    @Test
    @DisplayName("register - should return 422 with email error when email already exists")
    @WithAnonymousUser
    void givenDuplicateEmail_register_shouldReturn422WithEmailError() throws Exception {
        when(userService.registerCandidate(DEFAULT_FULL_NAME, DEFAULT_EMAIL, DEFAULT_PASSWORD))
                .thenThrow(new DuplicateResourceException("User already exists"));

        mockMvc.perform(post(REGISTER_URL)
                        .param("fullName", DEFAULT_FULL_NAME)
                        .param("email", DEFAULT_EMAIL)
                        .param("password", DEFAULT_PASSWORD)
                        .param("confirmPassword", DEFAULT_PASSWORD))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));
    }

    @Test
    @DisplayName("register - should create candidate, authenticate session, and redirect to target URL")
    @WithAnonymousUser
    void givenValidForm_register_shouldCreateCandidateAutoLoginAndRedirect() throws Exception {
        String savedApplyUrl = "/vacancies/00000000-0000-0000-0000-000000000010/apply";
        when(webSessionAuthenticator.authenticateAndResolveRedirect(
                eq(DEFAULT_EMAIL),
                eq(DEFAULT_PASSWORD),
                any(HttpServletRequest.class),
                any(HttpServletResponse.class),
                eq("/vacancies")
        )).thenReturn(savedApplyUrl);

        mockMvc.perform(post(REGISTER_URL)
                        .cookie(new Cookie("lang", "en"))
                        .param("fullName", DEFAULT_FULL_NAME)
                        .param("email", DEFAULT_EMAIL)
                        .param("password", DEFAULT_PASSWORD)
                        .param("confirmPassword", DEFAULT_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(savedApplyUrl))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).registerCandidate(DEFAULT_FULL_NAME, DEFAULT_EMAIL, DEFAULT_PASSWORD);
    }
}
