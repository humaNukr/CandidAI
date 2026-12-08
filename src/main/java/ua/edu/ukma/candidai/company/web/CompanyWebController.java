package ua.edu.ukma.candidai.company.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.company.dto.request.CreateCompanyRequest;
import ua.edu.ukma.candidai.company.service.CompanyService;

/**
 * Thymeleaf web controller for browsing and creating companies.
 */
@Controller
@RequestMapping("/companies")
@RequiredArgsConstructor
public class CompanyWebController {

    private final CompanyService companyService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public String listCompanies(
            @RequestParam(required = false) String name,
            Model model) {
        model.addAttribute("companies", companyService.getCompanies(name));
        model.addAttribute("searchName", name);
        if (!model.containsAttribute("companyForm")) {
            model.addAttribute("companyForm", new CreateCompanyRequest("", "", "", ""));
        }
        return "companies/list";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    public String createCompany(
            @Valid @ModelAttribute("companyForm") CreateCompanyRequest companyForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("companies", companyService.getCompanies(null));
            return "companies/list";
        }
        try {
            companyService.createCompany(companyForm);
            redirectAttributes.addFlashAttribute("successMessage", "Company created successfully.");
        } catch (DuplicateResourceException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/companies";
    }
}
