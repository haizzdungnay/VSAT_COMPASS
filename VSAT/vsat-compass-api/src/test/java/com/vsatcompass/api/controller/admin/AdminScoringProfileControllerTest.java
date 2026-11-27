package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.entity.ScoringProfile;
import com.vsatcompass.api.repository.ScoringProfileRepository;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.security.service.CustomUserDetailsService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminScoringProfileController.class)
@Import(AdminScoringProfileControllerTest.MethodSecurityConfig.class)
@DisplayName("AdminScoringProfileController - list active scoring profiles and RBAC")
class AdminScoringProfileControllerTest {

    @Resource
    MockMvc mockMvc;

    @MockBean
    ScoringProfileRepository scoringProfileRepository;

    @MockBean
    JwtUtils jwtUtils;

    @MockBean
    CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("GET /admin/scoring-profiles by CONTENT_ADMIN -> 200 with active profiles")
    @WithMockUser(roles = "CONTENT_ADMIN")
    void list_contentAdmin_returnsActiveProfiles() throws Exception {
        ScoringProfile sp = ScoringProfile.builder()
                .id(1L)
                .code("VSAT_2026_DRAFT_SPEC_150")
                .name("Quy chuẩn khảo sát V-SAT 2026")
                .maxRawScore(new BigDecimal("150.00"))
                .rules(Map.of("SINGLE_CHOICE", Map.of("correct", 6)))
                .version(1)
                .isActive(true)
                .build();
        when(scoringProfileRepository.findByIsActiveTrueOrderByIdAsc()).thenReturn(List.of(sp));

        mockMvc.perform(get("/admin/scoring-profiles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].code").value("VSAT_2026_DRAFT_SPEC_150"))
                .andExpect(jsonPath("$.data[0].maxRawScore").value(150.00));

        verify(scoringProfileRepository).findByIsActiveTrueOrderByIdAsc();
    }

    @Test
    @DisplayName("GET /admin/scoring-profiles by STUDENT -> 403 FORBIDDEN")
    @WithMockUser(roles = "STUDENT")
    void list_student_forbidden() throws Exception {
        mockMvc.perform(get("/admin/scoring-profiles"))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }
}
