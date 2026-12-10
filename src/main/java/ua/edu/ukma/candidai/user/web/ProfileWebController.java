package ua.edu.ukma.candidai.user.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.user.dto.response.UserProfileSnapshot;
import ua.edu.ukma.candidai.user.service.UserService;
import ua.edu.ukma.candidai.user.web.dto.NotificationEmailForm;

import java.util.Locale;

@Controller
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileWebController {

    private static final String PROFILE_VIEW = "profile";
    private static final String REDIRECT_PROFILE = "redirect:/profile";

    private final UserService userService;
    private final MessageSource messageSource;

    @Value("${notification.telegram.bot-username:candidaibot}")
    private String telegramBotUsername;

    @Value("${notification.telegram.enabled:false}")
    private boolean telegramEnabled;

    @GetMapping
    public String showProfile(Authentication authentication, Model model) {
        UserProfileSnapshot profile = userService.getProfileByEmail(authentication.getName());
        populateProfileModel(model, profile);
        model.addAttribute("emailForm", new NotificationEmailForm(profile.notificationEmail()));
        return PROFILE_VIEW;
    }

    @PostMapping("/notification-email")
    public String updateNotificationEmail(
            @Valid @ModelAttribute("emailForm") NotificationEmailForm emailForm,
            BindingResult bindingResult,
            Authentication authentication,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes,
            Locale locale,
            Model model) {

        String loginEmail = authentication.getName();
        if (bindingResult.hasErrors()) {
            response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
            populateProfileModel(model, userService.getProfileByEmail(loginEmail));
            return PROFILE_VIEW;
        }

        userService.updateNotificationEmail(loginEmail, emailForm.notificationEmail());
        String key = emailForm.notificationEmail() == null
                ? "profile.flash.emailReset"
                : "profile.flash.emailUpdated";
        redirectAttributes.addFlashAttribute(
                "successMessage",
                messageSource.getMessage(key, null, "Notification email settings saved.", locale)
        );
        return REDIRECT_PROFILE;
    }

    @PostMapping("/telegram/unlink")
    public String unlinkTelegram(
            Authentication authentication,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        userService.unlinkTelegram(authentication.getName());
        redirectAttributes.addFlashAttribute(
                "successMessage",
                messageSource.getMessage(
                        "profile.flash.telegramUnlinked",
                        null,
                        "Telegram account unlinked.",
                        locale
                )
        );
        return REDIRECT_PROFILE;
    }

    private void populateProfileModel(Model model, UserProfileSnapshot profile) {
        String cleanUsername = telegramBotUsername == null
                ? "candidaibot"
                : telegramBotUsername.replaceFirst("^@", "").trim();
        model.addAttribute("profile", profile);
        model.addAttribute("botUsername", cleanUsername);
        model.addAttribute("telegramEnabled", telegramEnabled);
        model.addAttribute("telegramDeepLink", "https://t.me/" + cleanUsername + "?start=" + profile.userId());
    }
}
