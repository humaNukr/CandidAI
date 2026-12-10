package ua.edu.ukma.candidai.common.audit.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.audit.dto.AuditLogResponse;
import ua.edu.ukma.candidai.common.audit.service.AuditLogQueryService;
import ua.edu.ukma.candidai.common.config.MethodSecurityConfiguration;
import ua.edu.ukma.candidai.common.config.TestSecurityConfiguration;
import ua.edu.ukma.candidai.common.exception.WebExceptionAdvice;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AuditLogWebController.class)
@Import({MethodSecurityConfiguration.class, TestSecurityConfiguration.class, WebExceptionAdvice.class})
@EnableSpringDataWebSupport
class AuditLogWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditLogQueryService auditLogQueryService;

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/audit - renders paginated audit log for ADMIN")
    void givenAdminRole_listAuditLogs_shouldRenderAuditView() throws Exception {
        AuditLogResponse entry = new AuditLogResponse(
                UUID.randomUUID(),
                "CREATE_VACANCY",
                "VacancyServiceImpl",
                "createVacancy",
                UUID.randomUUID(),
                "admin@candidai.com",
                "ADMIN",
                "trace-1",
                "127.0.0.1",
                15L,
                true,
                null,
                null,
                Instant.now()
        );
        when(auditLogQueryService.findAuditLogs(eq("CREATE"), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry)));

        mockMvc.perform(get("/admin/audit").param("action", "CREATE").param("success", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit"))
                .andExpect(model().attributeExists("auditPage"))
                .andExpect(model().attribute("selectedAction", "CREATE"))
                .andExpect(model().attribute("selectedSuccess", true));
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    @DisplayName("GET /admin/audit - forbids non-ADMIN roles with 403")
    void givenRecruiterRole_listAuditLogs_shouldReturnForbidden() throws Exception {
        when(auditLogQueryService.findAuditLogs(isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/admin/audit"))
                .andExpect(status().isForbidden());
    }
}
