package ua.edu.ukma.candidai.company.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.security.jwt.JwtValidatorService;
import ua.edu.ukma.candidai.company.service.CompanyService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(CompanyWebController.class)
class CompanyWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CompanyService companyService;

    @MockitoBean
    private JwtValidatorService jwtValidatorService;

    @Test
    @WithMockUser(roles = "CANDIDATE")
    void listCompanies_shouldRenderListView() throws Exception {
        when(companyService.getCompanies(any())).thenReturn(List.of());

        mockMvc.perform(get("/companies"))
                .andExpect(status().isOk())
                .andExpect(view().name("companies/list"));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    void createCompany_shouldCreateAndRedirect() throws Exception {
        mockMvc.perform(post("/companies")
                        .param("name", "Acme Tech")
                        .param("contactEmail", "hr@acme.test")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/companies"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(companyService).createCompany(any());
    }
}
