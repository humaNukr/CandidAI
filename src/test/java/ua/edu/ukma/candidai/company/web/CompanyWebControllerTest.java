package ua.edu.ukma.candidai.company.web;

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
import ua.edu.ukma.candidai.company.dto.request.UpdateCompanyRequest;
import ua.edu.ukma.candidai.company.service.CompanyService;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static ua.edu.ukma.candidai.company.CompanyTestResources.*;

@WebMvcTest(CompanyWebController.class)
// Import method security and web exception advice because @WebMvcTest excludes them by default.
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
class CompanyWebControllerTest {

    private static final String COMPANIES_URL = "/companies";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CompanyService companyService;

    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("GET /companies - should render list view for authenticated user")
    void givenAuthenticatedUser_listCompanies_shouldRenderListView() throws Exception {
        when(companyService.getCompanies(isNull())).thenReturn(List.of(sampleCompanySummaryResponse()));

        mockMvc.perform(get(COMPANIES_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/list"))
                .andExpect(model().attributeExists("companies", "companyForm"));
    }

    // Verify an existing flash companyForm is kept intact alongside a name filter query.
    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("GET /companies?name=Tech - should pass search filter and preserve pre-existing companyForm")
    void givenSearchQueryAndFlashForm_listCompanies_shouldPreserveFlashForm() throws Exception {
        when(companyService.getCompanies("Tech")).thenReturn(List.of(sampleCompanySummaryResponse()));

        mockMvc.perform(get(COMPANIES_URL)
                        .param("name", "Tech")
                        .flashAttr("companyForm", sampleCreateCompanyRequest()))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/list"))
                .andExpect(model().attribute("searchName", "Tech"))
                .andExpect(model().attribute("companyForm", sampleCreateCompanyRequest()));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /companies - valid form should create company and redirect with successMessage")
    void givenValidForm_createCompany_shouldCreateAndRedirect() throws Exception {
        when(companyService.createCompany(sampleCreateCompanyRequest())).thenReturn(sampleCompanyResponse());

        mockMvc.perform(post(COMPANIES_URL)
                        .param("name", DEFAULT_NAME)
                        .param("description", DEFAULT_DESCRIPTION)
                        .param("logoUrl", DEFAULT_LOGO_URL)
                        .param("contactEmail", DEFAULT_CONTACT_EMAIL)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(COMPANIES_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(companyService).createCompany(sampleCreateCompanyRequest());
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("POST /companies - invalid form should return companies/list with field errors")
    void givenInvalidForm_createCompany_shouldReturnFormErrors() throws Exception {
        when(companyService.getCompanies(isNull())).thenReturn(List.of(sampleCompanySummaryResponse()));

        mockMvc.perform(post(COMPANIES_URL)
                        .param("name", "")
                        .param("contactEmail", "not-an-email")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/list"))
                .andExpect(model().attributeHasFieldErrors("companyForm", "name", "contactEmail"));

        verify(companyService, never()).createCompany(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /companies - duplicate name should be handled by @ExceptionHandler and flash error")
    void givenDuplicateCompanyName_createCompany_shouldRedirectWithErrorMessage() throws Exception {
        when(companyService.createCompany(sampleCreateCompanyRequest()))
                .thenThrow(new DuplicateResourceException(expectedDuplicateCompanyNameMessage(DEFAULT_NAME)));

        mockMvc.perform(post(COMPANIES_URL)
                        .param("name", DEFAULT_NAME)
                        .param("description", DEFAULT_DESCRIPTION)
                        .param("logoUrl", DEFAULT_LOGO_URL)
                        .param("contactEmail", DEFAULT_CONTACT_EMAIL)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(COMPANIES_URL))
                .andExpect(flash().attribute("errorMessage", expectedDuplicateCompanyNameMessage(DEFAULT_NAME)));
    }

    @Test
    @WithMockUser(roles = "CANDIDATE")
    @DisplayName("POST /companies - should forbid CANDIDATE role with 403")
    void givenCandidateRole_createCompany_shouldReturnForbidden() throws Exception {
        mockMvc.perform(post(COMPANIES_URL)
                        .param("name", DEFAULT_NAME)
                        .param("contactEmail", DEFAULT_CONTACT_EMAIL)
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(companyService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /companies/{id}/edit - should render edit form for ADMIN")
    void givenAdminRole_showEditForm_shouldRenderEditForm() throws Exception {
        when(companyService.getCompanyById(DEFAULT_COMPANY_ID)).thenReturn(sampleCompanyResponse());

        mockMvc.perform(get(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/edit"))
                .andExpect(model().attributeExists("company", "editForm"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /companies/{id}/edit - should forbid RECRUITER with 403")
    void givenRecruiterRole_showEditForm_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/edit"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /companies/{id}/edit - valid form updates company and redirects")
    void givenValidEditForm_updateCompany_shouldUpdateAndRedirect() throws Exception {
        UpdateCompanyRequest expected = new UpdateCompanyRequest(
                DEFAULT_NAME, DEFAULT_DESCRIPTION, DEFAULT_LOGO_URL, DEFAULT_CONTACT_EMAIL
        );
        when(companyService.updateCompany(DEFAULT_COMPANY_ID, expected)).thenReturn(sampleCompanyResponse());

        mockMvc.perform(post(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/edit")
                        .param("name", DEFAULT_NAME)
                        .param("description", DEFAULT_DESCRIPTION)
                        .param("logoUrl", DEFAULT_LOGO_URL)
                        .param("contactEmail", DEFAULT_CONTACT_EMAIL)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(COMPANIES_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(companyService).updateCompany(DEFAULT_COMPANY_ID, expected);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /companies/{id}/delete - ADMIN deletes company and redirects")
    void givenAdminRole_deleteCompany_shouldDeleteAndRedirect() throws Exception {
        mockMvc.perform(post(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/delete").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(COMPANIES_URL))
                .andExpect(flash().attributeExists("successMessage"));

        verify(companyService).deleteCompany(DEFAULT_COMPANY_ID);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /companies/{id}/edit - blank name should re-render the edit form with errors")
    void givenBlankName_updateCompany_shouldRerenderEditForm() throws Exception {
        when(companyService.getCompanyById(DEFAULT_COMPANY_ID)).thenReturn(sampleCompanyResponse());

        mockMvc.perform(post(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/edit")
                        .param("name", "")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/edit"))
                .andExpect(model().attributeHasFieldErrors("editForm", "name"))
                .andExpect(model().attributeExists("company"));

        verify(companyService, never()).updateCompany(any(), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /companies/{id}/edit - duplicate name should attach the conflict to the name field")
    void givenDuplicateName_updateCompany_shouldAttachFieldError() throws Exception {
        when(companyService.getCompanyById(DEFAULT_COMPANY_ID)).thenReturn(sampleCompanyResponse());
        when(companyService.updateCompany(eq(DEFAULT_COMPANY_ID), any()))
                .thenThrow(new DuplicateResourceException("Company already exists"));

        mockMvc.perform(post(COMPANIES_URL + "/" + DEFAULT_COMPANY_ID + "/edit")
                        .param("name", DEFAULT_NAME)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/edit"))
                .andExpect(model().attributeHasFieldErrors("editForm", "name"));
    }
}
