package ua.edu.ukma.candidai.user.web;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;
import ua.edu.ukma.candidai.user.dto.response.UserProfileSnapshot;
import ua.edu.ukma.candidai.user.service.UserService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import static ua.edu.ukma.candidai.user.UserTestResources.CUSTOM_NOTIFICATION_EMAIL;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_EMAIL;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_FULL_NAME;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_USER_ID;

@WebMvcTest(controllers = ProfileWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
@TestPropertySource(properties = {
        "notification.telegram.bot-username=candidaibot",
        "notification.telegram.enabled=true"
})
class ProfileWebControllerTest {

    private static final String PROFILE_URL = "/profile";
    private static final String EXPECTED_DEEP_LINK = "https://t.me/candidaibot?start=" + DEFAULT_USER_ID;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    @DisplayName("showProfile - should render profile view with Telegram deep link when chat is unlinked")
    @WithMockUser(username = DEFAULT_EMAIL, roles = "CANDIDATE")
    void givenUnlinkedUser_showProfile_shouldRenderProfileWithTelegramDeepLink() throws Exception {
        UserProfileSnapshot snapshot = new UserProfileSnapshot(
                DEFAULT_USER_ID, DEFAULT_FULL_NAME, DEFAULT_EMAIL, null, DEFAULT_EMAIL, null
        );
        when(userService.getProfileByEmail(DEFAULT_EMAIL)).thenReturn(snapshot);

        MvcResult result = mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(model().attribute("profile", snapshot))
                .andExpect(model().attribute("telegramDeepLink", EXPECTED_DEEP_LINK))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .contains(EXPECTED_DEEP_LINK)
                .doesNotContain("/start ");
    }

    @Test
    @DisplayName("updateNotificationEmail - should return 422 when email format is invalid")
    @WithMockUser(username = DEFAULT_EMAIL, roles = "CANDIDATE")
    void givenInvalidEmail_updateNotificationEmail_shouldReturn422AndRenderProfile() throws Exception {
        UserProfileSnapshot snapshot = new UserProfileSnapshot(
                DEFAULT_USER_ID, DEFAULT_FULL_NAME, DEFAULT_EMAIL, null, DEFAULT_EMAIL, null
        );
        when(userService.getProfileByEmail(DEFAULT_EMAIL)).thenReturn(snapshot);

        mockMvc.perform(post(PROFILE_URL + "/notification-email")
                        .param("notificationEmail", "invalid-email"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(view().name("profile"))
                .andExpect(model().attributeHasFieldErrors("emailForm", "notificationEmail"));

        verify(userService, never()).updateNotificationEmail(any(), any());
    }

    @Test
    @DisplayName("updateNotificationEmail - should update email and redirect to /profile (PRG)")
    @WithMockUser(username = DEFAULT_EMAIL, roles = "CANDIDATE")
    void givenValidEmail_updateNotificationEmail_shouldSaveAndRedirect() throws Exception {
        mockMvc.perform(post(PROFILE_URL + "/notification-email")
                        .cookie(new Cookie("lang", "uk"))
                        .param("notificationEmail", CUSTOM_NOTIFICATION_EMAIL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(PROFILE_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).updateNotificationEmail(DEFAULT_EMAIL, CUSTOM_NOTIFICATION_EMAIL);
    }

    @Test
    @DisplayName("unlinkTelegram - should clear telegram chat link and redirect to /profile (PRG)")
    @WithMockUser(username = DEFAULT_EMAIL, roles = "CANDIDATE")
    void givenAuthenticatedUser_unlinkTelegram_shouldUnlinkAndRedirect() throws Exception {
        mockMvc.perform(post(PROFILE_URL + "/telegram/unlink")
                        .cookie(new Cookie("lang", "en")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(PROFILE_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).unlinkTelegram(DEFAULT_EMAIL);
    }
}
