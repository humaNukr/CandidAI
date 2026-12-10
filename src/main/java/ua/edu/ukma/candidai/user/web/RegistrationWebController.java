package ua.edu.ukma.candidai.user.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.security.web.WebSessionAuthenticator;
import ua.edu.ukma.candidai.user.service.UserService;
import ua.edu.ukma.candidai.user.web.dto.RegisterForm;

import java.util.Locale;

@Controller
@RequestMapping("/register")
@RequiredArgsConstructor
public class RegistrationWebController {

    private static final String REGISTER_VIEW = "register";
    private static final String DEFAULT_TARGET_URL = "/vacancies";

    private final UserService userService;
    private final WebSessionAuthenticator webSessionAuthenticator;
    private final MessageSource messageSource;

    @GetMapping
    public String showRegisterForm(Authentication authentication, Model model) {
        if (isLoggedIn(authentication)) {
            return "redirect:" + DEFAULT_TARGET_URL;
        }
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", RegisterForm.empty());
        }
        return REGISTER_VIEW;
    }

    @PostMapping
    public String register(
            @Valid @ModelAttribute("form") RegisterForm form,
            BindingResult bindingResult,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes,
            Locale locale) {

        if (bindingResult.hasErrors()) {
            response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
            return REGISTER_VIEW;
        }

        try {
            userService.registerCandidate(form.fullName(), form.email(), form.password());
        } catch (DuplicateResourceException ex) {
            String duplicateMessage = messageSource.getMessage(
                    "register.form.email.duplicate",
                    null,
                    ex.getMessage(),
                    locale
            );
            bindingResult.rejectValue("email", "register.form.email.duplicate", duplicateMessage);
            response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
            return REGISTER_VIEW;
        }

        String normalizedEmail = form.email().trim().toLowerCase(Locale.ROOT);
        String targetUrl = webSessionAuthenticator.authenticateAndResolveRedirect(
                normalizedEmail,
                form.password(),
                request,
                response,
                DEFAULT_TARGET_URL
        );
        String successMessage = messageSource.getMessage(
                "register.flash.success",
                null,
                "Welcome! Your candidate account has been created.",
                locale
        );
        redirectAttributes.addFlashAttribute("successMessage", successMessage);
        return "redirect:" + targetUrl;
    }

    private static boolean isLoggedIn(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
