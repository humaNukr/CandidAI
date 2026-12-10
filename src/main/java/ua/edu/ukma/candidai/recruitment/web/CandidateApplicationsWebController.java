package ua.edu.ukma.candidai.recruitment.web;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/applications/my")
@RequiredArgsConstructor
public class CandidateApplicationsWebController {

    private final ApplyWebFacade applyWebFacade;

    @GetMapping
    @PreAuthorize("hasRole('CANDIDATE')")
    public String listMyApplications(Model model, Authentication authentication) {
        String email = authentication != null ? authentication.getName() : null;
        model.addAttribute("applications", applyWebFacade.loadMyApplications(email));
        return "applications/my-list";
    }
}
