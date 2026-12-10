package ua.edu.ukma.candidai.user.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.dto.request.CreateUserRequest;
import ua.edu.ukma.candidai.user.dto.request.UpdateUserRequest;
import ua.edu.ukma.candidai.user.dto.response.UserResponse;
import ua.edu.ukma.candidai.user.service.UserService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_EMAIL;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_FULL_NAME;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_NOW;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_PASSWORD;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_ROLE;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_TELEGRAM_CHAT_ID;
import static ua.edu.ukma.candidai.user.UserTestResources.DEFAULT_USER_ID;
import static ua.edu.ukma.candidai.user.UserTestResources.UPDATED_FULL_NAME;
import static ua.edu.ukma.candidai.user.UserTestResources.UPDATED_TELEGRAM_CHAT_ID;

@WebMvcTest(UserWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class UserWebControllerTest {

    private static final String USERS_URL = "/admin/users";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    private static UserResponse sampleUser(String email) {
        return new UserResponse(
                DEFAULT_USER_ID,
                DEFAULT_FULL_NAME,
                email,
                DEFAULT_ROLE,
                DEFAULT_TELEGRAM_CHAT_ID,
                DEFAULT_NOW
        );
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("GET /admin/users - renders user list for ADMIN")
    void givenAdminRole_listUsers_shouldRenderUsersView() throws Exception {
        when(userService.getAllUsers(isNull())).thenReturn(List.of(sampleUser(DEFAULT_EMAIL)));

        mockMvc.perform(get(USERS_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"))
                .andExpect(model().attributeExists("users", "roles", "createForm"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /admin/users - forbids non-ADMIN roles with 403")
    void givenRecruiterRole_listUsers_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(USERS_URL))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users - valid form creates user and redirects")
    void givenValidForm_createUser_shouldCreateAndRedirect() throws Exception {
        CreateUserRequest expected = new CreateUserRequest(
                DEFAULT_FULL_NAME, DEFAULT_EMAIL, DEFAULT_PASSWORD, DEFAULT_ROLE, DEFAULT_TELEGRAM_CHAT_ID
        );
        when(userService.createUser(expected)).thenReturn(sampleUser(DEFAULT_EMAIL));

        mockMvc.perform(post(USERS_URL)
                        .param("fullName", DEFAULT_FULL_NAME)
                        .param("email", DEFAULT_EMAIL)
                        .param("password", DEFAULT_PASSWORD)
                        .param("role", DEFAULT_ROLE.name())
                        .param("telegramChatId", DEFAULT_TELEGRAM_CHAT_ID)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(USERS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).createUser(expected);
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users - duplicate email shows field error on email")
    void givenDuplicateEmail_createUser_shouldRenderFieldError() throws Exception {
        when(userService.createUser(any())).thenThrow(new DuplicateResourceException("Exists"));
        when(userService.getAllUsers(isNull())).thenReturn(List.of());

        mockMvc.perform(post(USERS_URL)
                        .param("fullName", DEFAULT_FULL_NAME)
                        .param("email", DEFAULT_EMAIL)
                        .param("password", DEFAULT_PASSWORD)
                        .param("role", UserRole.CANDIDATE.name())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"))
                .andExpect(model().attributeHasFieldErrors("createForm", "email"));
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("GET/POST /admin/users/{id}/edit - updates user details and redirects")
    void givenValidEditForm_updateUser_shouldUpdateAndRedirect() throws Exception {
        UpdateUserRequest expected = new UpdateUserRequest(UPDATED_FULL_NAME, UPDATED_TELEGRAM_CHAT_ID);
        when(userService.getUserById(DEFAULT_USER_ID)).thenReturn(sampleUser(DEFAULT_EMAIL));

        mockMvc.perform(get(USERS_URL + "/" + DEFAULT_USER_ID + "/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user-edit"))
                .andExpect(model().attributeExists("user", "editForm"));

        mockMvc.perform(post(USERS_URL + "/" + DEFAULT_USER_ID + "/edit")
                        .param("fullName", UPDATED_FULL_NAME)
                        .param("telegramChatId", UPDATED_TELEGRAM_CHAT_ID)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(USERS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).updateUser(DEFAULT_USER_ID, expected);
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users/{id}/delete - prevents admin from deleting own account")
    void givenSelfDelete_deleteUser_shouldFlashErrorAndSkipDelete() throws Exception {
        when(userService.getUserById(DEFAULT_USER_ID)).thenReturn(sampleUser("admin@candidai.com"));

        mockMvc.perform(post(USERS_URL + "/" + DEFAULT_USER_ID + "/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(USERS_URL))
                .andExpect(flash().attributeExists("errorMessage"));

        verify(userService, never()).deleteUser(any());
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users/{id}/delete - deletes another user and redirects")
    void givenOtherUser_deleteUser_shouldDeleteAndRedirect() throws Exception {
        when(userService.getUserById(DEFAULT_USER_ID)).thenReturn(sampleUser(DEFAULT_EMAIL));

        mockMvc.perform(post(USERS_URL + "/" + DEFAULT_USER_ID + "/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(USERS_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(userService).deleteUser(DEFAULT_USER_ID);
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users - invalid form should re-render the list with field errors")
    void givenInvalidForm_createUser_shouldRerenderListWithErrors() throws Exception {
        when(userService.getAllUsers(isNull())).thenReturn(List.of(sampleUser(DEFAULT_EMAIL)));

        mockMvc.perform(post(USERS_URL)
                        .param("fullName", "")
                        .param("email", "not-an-email")
                        .param("password", "1")
                        .param("role", "CANDIDATE")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"))
                .andExpect(model().attributeHasFieldErrors("createForm", "fullName", "email", "password"))
                .andExpect(model().attributeExists("users", "roles"));

        verify(userService, never()).createUser(any());
    }

    @Test
    @WithMockUser(username = "admin@candidai.com", roles = "ADMIN")
    @DisplayName("POST /admin/users/{id}/edit - blank full name should re-render the edit form")
    void givenBlankFullName_updateUser_shouldRerenderEditForm() throws Exception {
        when(userService.getUserById(DEFAULT_USER_ID)).thenReturn(sampleUser(DEFAULT_EMAIL));

        mockMvc.perform(post(USERS_URL + "/" + DEFAULT_USER_ID + "/edit")
                        .param("fullName", "")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user-edit"))
                .andExpect(model().attributeHasFieldErrors("editForm", "fullName"))
                .andExpect(model().attributeExists("user"));

        verify(userService, never()).updateUser(any(), any());
    }
}
