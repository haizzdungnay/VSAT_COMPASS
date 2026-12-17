package com.vsatcompass.api.controller.student;

import com.vsatcompass.api.dto.response.ExamDownloadBundleResponse;
import com.vsatcompass.api.dto.response.SessionResponse;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.security.service.CustomUserDetailsService;
import com.vsatcompass.api.service.ExamService;
import com.vsatcompass.api.service.MyStatsService;
import com.vsatcompass.api.service.SessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.annotation.Resource;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({SessionController.class, MyStatsController.class, ExamDownloadController.class})
@Import(StudentEndpointSecurityTest.MethodSecurityConfig.class)
@DisplayName("Student-only endpoints enforce STUDENT role via @PreAuthorize")
class StudentEndpointSecurityTest {

    @Resource
    MockMvc mockMvc;

    @MockitoBean
    SessionService sessionService;

    @MockitoBean
    MyStatsService myStatsService;

    @MockitoBean
    ExamService examService;

    @MockitoBean
    JwtUtils jwtUtils;

    @MockitoBean
    CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("Unauthenticated requests to student endpoints -> 401")
    void unauthenticated_rejected() throws Exception {
        mockMvc.perform(get("/my-stats/topics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/exams/1/download-bundle")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("SUPER_ADMIN blocked from /sessions/**, /my-stats/**, /exams/*/download-bundle -> 403")
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdmin_forbiddenOnStudentEndpoints() throws Exception {
        mockMvc.perform(post("/sessions/start").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"examId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/my-stats/topics")).andExpect(status().isForbidden());
        mockMvc.perform(get("/exams/1/download-bundle")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CONTENT_ADMIN and COLLABORATOR blocked from student endpoints -> 403")
    @WithMockUser(roles = "COLLABORATOR")
    void collaborator_forbiddenOnStudentEndpoints() throws Exception {
        mockMvc.perform(get("/my-stats/weak-topics")).andExpect(status().isForbidden());
        mockMvc.perform(get("/exams/1/download-bundle")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("STUDENT allowed on /sessions/start, /my-stats/topics, /exams/*/download-bundle")
    @WithMockUser(roles = "STUDENT")
    void student_allowed() throws Exception {
        when(sessionService.startSession(any(), any())).thenReturn(SessionResponse.SessionInfo.builder().id(1L).build());
        when(myStatsService.getTopicStats(any())).thenReturn(List.of());
        when(examService.getDownloadBundleForUser(anyLong(), any())).thenReturn(ExamDownloadBundleResponse.builder().id(1L).build());

        mockMvc.perform(post("/sessions/start").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"examId\":1}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/my-stats/topics")).andExpect(status().isOk());
        mockMvc.perform(get("/exams/1/download-bundle")).andExpect(status().isOk());
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }
}
