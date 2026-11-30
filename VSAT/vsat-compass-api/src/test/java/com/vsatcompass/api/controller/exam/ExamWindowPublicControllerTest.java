package com.vsatcompass.api.controller.exam;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.AdminExamWindowResponse;
import com.vsatcompass.api.service.AdminExamWindowService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExamWindowPublicControllerTest {

    @Mock
    private AdminExamWindowService adminExamWindowService;

    @InjectMocks
    private ExamWindowPublicController controller;

    @Test
    @DisplayName("listOpenWindows returns RUNNING and UPCOMING windows and excludes CLOSED")
    void listOpenWindows_filtersClosedWindows() {
        AdminExamWindowResponse running = AdminExamWindowResponse.builder()
                .id(1L).windowCode("WIN_RUN").status("RUNNING").build();
        AdminExamWindowResponse upcoming = AdminExamWindowResponse.builder()
                .id(2L).windowCode("WIN_UP").status("UPCOMING").build();
        AdminExamWindowResponse closed = AdminExamWindowResponse.builder()
                .id(3L).windowCode("WIN_CLOSED").status("CLOSED").build();

        when(adminExamWindowService.listWindows(null, null)).thenReturn(List.of(running, upcoming, closed));

        ResponseEntity<ApiResponse<List<AdminExamWindowResponse>>> response = controller.listOpenWindows();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData())
                .extracting(AdminExamWindowResponse::getWindowCode)
                .containsExactly("WIN_RUN", "WIN_UP");
    }
}
