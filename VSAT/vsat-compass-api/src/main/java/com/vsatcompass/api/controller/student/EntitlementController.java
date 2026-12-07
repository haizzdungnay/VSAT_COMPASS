package com.vsatcompass.api.controller.student;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.UserExamAccessResponse;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/entitlements")
@RequiredArgsConstructor
@Tag(name = "Entitlements", description = "Student exam entitlements and transaction history")
public class EntitlementController {

    private final EntitlementService entitlementService;

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "List active exam entitlements of current student")
    public ResponseEntity<ApiResponse<List<UserExamAccessResponse>>> listMyAccess() {
        return ResponseEntity.ok(ApiResponse.success(
                entitlementService.listMyAccess(SecurityUtils.getCurrentUserId())));
    }

    @GetMapping("/me/transactions")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "List transaction history of current student")
    public ResponseEntity<ApiResponse<Page<TransactionResponse>>> listMyTransactions(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                entitlementService.listMyTransactions(SecurityUtils.getCurrentUserId(), pageable)));
    }
}
