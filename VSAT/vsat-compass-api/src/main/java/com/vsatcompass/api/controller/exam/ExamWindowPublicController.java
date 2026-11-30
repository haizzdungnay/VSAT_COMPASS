package com.vsatcompass.api.controller.exam;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.AdminExamWindowResponse;
import com.vsatcompass.api.service.AdminExamWindowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/exam-windows")
@RequiredArgsConstructor
@Tag(name = "Public-ExamWindows", description = "Public listing of upcoming and active exam windows for CBT lobby")
public class ExamWindowPublicController {

    private final AdminExamWindowService adminExamWindowService;

    @GetMapping
    @Operation(summary = "List active and upcoming exam windows")
    public ResponseEntity<ApiResponse<List<AdminExamWindowResponse>>> listOpenWindows() {
        List<AdminExamWindowResponse> openWindows = adminExamWindowService.listWindows(null, null).stream()
                .filter(w -> "RUNNING".equalsIgnoreCase(w.getStatus())
                        || "UPCOMING".equalsIgnoreCase(w.getStatus()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(openWindows));
    }
}
