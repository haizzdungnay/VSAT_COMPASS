package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.dto.response.AdminSessionDetailResponse;
import com.vsatcompass.api.dto.response.AdminSessionSummaryResponse;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.security.service.CustomUserDetailsService;
import com.vsatcompass.api.service.AdminSessionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminSessionController.class)
@Import(AdminSessionControllerTest.MethodSecurityConfig.class)
@DisplayName("AdminSessionController - monitoring, detail logs, export, and RBAC")
class AdminSessionControllerTest {

    @Resource
    MockMvc mockMvc;

    @MockBean
    AdminSessionService adminSessionService;

    @MockBean
    JwtUtils jwtUtils;

    @MockBean
    CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("GET /admin/sessions by CONTENT_ADMIN -> 200")
    @WithMockUser(roles = "CONTENT_ADMIN")
    void list_contentAdmin_succeeds() throws Exception {
        when(adminSessionService.listSessions(any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(
                        AdminSessionSummaryResponse.builder().id(10L).studentName("Thí sinh A").build()
                )));

        mockMvc.perform(get("/admin/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(10))
                .andExpect(jsonPath("$.data.content[0].studentName").value("Thí sinh A"));
    }

    @Test
    @DisplayName("GET /admin/sessions/10 by SUPER_ADMIN -> 200")
    @WithMockUser(roles = "SUPER_ADMIN")
    void detail_superAdmin_succeeds() throws Exception {
        when(adminSessionService.getSessionDetail(10L)).thenReturn(
                AdminSessionDetailResponse.builder().id(10L).violationCount(2).build());

        mockMvc.perform(get("/admin/sessions/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.violationCount").value(2));
    }

    @Test
    @DisplayName("GET /admin/sessions by STUDENT -> 403 FORBIDDEN")
    @WithMockUser(roles = "STUDENT")
    void list_student_forbidden() throws Exception {
        mockMvc.perform(get("/admin/sessions"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /admin/sessions/export?format=csv -> 200 with attachment header, invalid format -> 400")
    @WithMockUser(roles = "CONTENT_ADMIN")
    void export_csvAndInvalidFormat() throws Exception {
        when(adminSessionService.exportSessionsCsv(any(), any(), any())).thenReturn("a,b\n".getBytes());

        mockMvc.perform(get("/admin/sessions/export?format=csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"vsat_sessions_export.csv\""));

        mockMvc.perform(get("/admin/sessions/export?format=pdf"))
                .andExpect(status().isBadRequest());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }
}
