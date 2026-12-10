package ua.edu.ukma.candidai.company.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.company.dto.request.CreateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.request.UpdateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.response.CompanyResponse;
import ua.edu.ukma.candidai.company.service.CompanyService;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Controller
@RequestMapping("/companies")
@RequiredArgsConstructor
public class CompanyWebController {

    private static final String REDIRECT_COMPANIES = "redirect:/companies";
    private static final String VIEW_LIST = "companies/list";
    private static final String VIEW_EDIT = "companies/edit";
    private static final String FLASH_SUCCESS = "successMessage";
    private static final String FLASH_ERROR = "errorMessage";

    private final CompanyService companyService;
    private final MessageSource messageSource;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public String listCompanies(@RequestParam(required = false) String name, Model model) {
        populateCompaniesModel(model, name);
        // Preserve an existing flash form attribute (e.g. after redirect) instead of overwriting.
        if (!model.containsAttribute("companyForm")) {
            model.addAttribute("companyForm", new CreateCompanyRequest("", "", "", ""));
        }
        return VIEW_LIST;
    }

    @PostMapping
    // Web UI allows both ADMIN and RECRUITER to create companies, unlike the ADMIN-only REST endpoint.
    @PreAuthorize("hasAnyRole('ADMIN', 'RECRUITER')")
    public String createCompany(
            @Valid @ModelAttribute("companyForm") CreateCompanyRequest companyForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            // Re-populate the companies table before re-rendering the combined list-and-create page.
            populateCompaniesModel(model, null);
            return VIEW_LIST;
        }

        companyService.createCompany(companyForm);
        return redirectSuccess(redirectAttributes, "company.msg.created", "Company created successfully.", locale);
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String showEditForm(@PathVariable UUID id, Model model) {
        CompanyResponse company = companyService.getCompanyById(id);
        model.addAttribute("company", company);
        if (!model.containsAttribute("editForm")) {
            model.addAttribute("editForm", new UpdateCompanyRequest(
                    company.name(),
                    Objects.requireNonNullElse(company.description(), ""),
                    Objects.requireNonNullElse(company.logoUrl(), ""),
                    Objects.requireNonNullElse(company.contactEmail(), "")
            ));
        }
        return VIEW_EDIT;
    }

    @PostMapping("/{id}/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateCompany(
            @PathVariable UUID id,
            @Valid @ModelAttribute("editForm") UpdateCompanyRequest editForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            Locale locale) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("company", companyService.getCompanyById(id));
            return VIEW_EDIT;
        }
        try {
            companyService.updateCompany(id, editForm);
            return redirectSuccess(redirectAttributes, "company.msg.updated", "Company updated successfully.", locale);
        } catch (DuplicateResourceException ex) {
            // Keep edited form values on the edit page and attach the duplicate conflict to the name field.
            bindingResult.rejectValue("name", "company.name.duplicate", ex.getMessage());
            model.addAttribute("company", companyService.getCompanyById(id));
            return VIEW_EDIT;
        }
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('ADMIN')")
    public String deleteCompany(
            @PathVariable UUID id,
            RedirectAttributes redirectAttributes,
            Locale locale) {
        companyService.deleteCompany(id);
        return redirectSuccess(redirectAttributes, "company.msg.deleted", "Company deleted successfully.", locale);
    }

    // Convert duplicate name conflict into a flash error and redirect to keep the list page clean.
    @ExceptionHandler(DuplicateResourceException.class)
    public String handleDuplicateCompany(DuplicateResourceException ex, RedirectAttributes redirectAttributes) {
        log.warn("Duplicate company submission: {}", ex.getMessage());
        redirectAttributes.addFlashAttribute(FLASH_ERROR, ex.getMessage());
        return REDIRECT_COMPANIES;
    }

    private void populateCompaniesModel(Model model, String searchName) {
        model.addAttribute("companies", companyService.getCompanies(searchName));
        model.addAttribute("searchName", searchName);
    }

    private String redirectSuccess(
            RedirectAttributes redirectAttributes,
            String code,
            String defaultMessage,
            Locale locale) {
        redirectAttributes.addFlashAttribute(
                FLASH_SUCCESS,
                messageSource.getMessage(code, null, defaultMessage, locale)
        );
        return REDIRECT_COMPANIES;
    }
}
