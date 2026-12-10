package ua.edu.ukma.candidai.user.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.dto.request.CreateUserRequest;
import ua.edu.ukma.candidai.user.dto.request.UpdateUserRequest;
import ua.edu.ukma.candidai.user.dto.response.UserResponse;
import ua.edu.ukma.candidai.user.service.UserService;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Controller
@RequestMapping("/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserWebController {

    private static final String REDIRECT_USERS = "redirect:/admin/users";
    private static final String VIEW_LIST = "admin/users";
    private static final String VIEW_EDIT = "admin/user-edit";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";

    private final UserService userService;
    private final MessageSource messageSource;

    @GetMapping
    public String listUsers(
            @RequestParam(required = false) UserRole role,
            Model model,
            Authentication authentication
    ) {
        populateListModel(model, role, authentication);
        if (!model.containsAttribute("createForm")) {
            model.addAttribute("createForm", new CreateUserRequest("", "", "", UserRole.CANDIDATE, ""));
        }
        return VIEW_LIST;
    }

    @PostMapping
    public String createUser(
            @Valid @ModelAttribute("createForm") CreateUserRequest createForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            Authentication authentication,
            Locale locale
    ) {
        if (bindingResult.hasErrors()) {
            populateListModel(model, null, authentication);
            return VIEW_LIST;
        }
        try {
            CreateUserRequest normalized = new CreateUserRequest(
                    createForm.fullName(),
                    createForm.email(),
                    createForm.password(),
                    createForm.role(),
                    trimToNull(createForm.telegramChatId())
            );
            userService.createUser(normalized);
            return redirectSuccess(redirectAttributes, "user.msg.created", "User created successfully.", locale);
        } catch (DuplicateResourceException ex) {
            log.warn("Duplicate user creation rejected: {}", ex.getMessage());
            String message = messageSource.getMessage(
                    "user.email.duplicate", null, ex.getMessage(), locale);
            bindingResult.rejectValue("email", "user.email.duplicate", message);
            populateListModel(model, null, authentication);
            return VIEW_LIST;
        }
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable UUID id, Model model) {
        UserResponse user = userService.getUserById(id);
        model.addAttribute("user", user);
        if (!model.containsAttribute("editForm")) {
            model.addAttribute("editForm", new UpdateUserRequest(
                    user.fullName(),
                    Objects.requireNonNullElse(user.telegramChatId(), "")
            ));
        }
        return VIEW_EDIT;
    }

    @PostMapping("/{id}/edit")
    public String updateUser(
            @PathVariable UUID id,
            @Valid @ModelAttribute("editForm") UpdateUserRequest editForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            Locale locale
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("user", userService.getUserById(id));
            return VIEW_EDIT;
        }
        UpdateUserRequest normalized = new UpdateUserRequest(
                editForm.fullName().trim(),
                trimToNull(editForm.telegramChatId())
        );
        userService.updateUser(id, normalized);
        return redirectSuccess(redirectAttributes, "user.msg.updated", "User updated successfully.", locale);
    }

    @PostMapping("/{id}/delete")
    public String deleteUser(
            @PathVariable UUID id,
            RedirectAttributes redirectAttributes,
            Authentication authentication,
            Locale locale
    ) {
        UserResponse target = userService.getUserById(id);
        // Prevent locking out the active admin session by deleting one's own account from the UI.
        if (authentication != null && target.email().equalsIgnoreCase(authentication.getName())) {
            String message = messageSource.getMessage(
                    "user.msg.cannotDeleteSelf",
                    null,
                    "You cannot delete your own account.",
                    locale
            );
            redirectAttributes.addFlashAttribute(FLASH_ERROR, message);
            return REDIRECT_USERS;
        }
        userService.deleteUser(id);
        return redirectSuccess(redirectAttributes, "user.msg.deleted", "User deleted successfully.", locale);
    }

    private void populateListModel(Model model, UserRole selectedRole, Authentication authentication) {
        model.addAttribute("users", userService.getAllUsers(selectedRole));
        model.addAttribute("selectedRole", selectedRole);
        model.addAttribute("roles", UserRole.values());
        model.addAttribute("currentUserEmail", authentication != null ? authentication.getName() : null);
    }

    private String redirectSuccess(
            RedirectAttributes redirectAttributes,
            String code,
            String defaultMessage,
            Locale locale
    ) {
        redirectAttributes.addFlashAttribute(
                FLASH_SUCCESS,
                messageSource.getMessage(code, null, defaultMessage, locale)
        );
        return REDIRECT_USERS;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
