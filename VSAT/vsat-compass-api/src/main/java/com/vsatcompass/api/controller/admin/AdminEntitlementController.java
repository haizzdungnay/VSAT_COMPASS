package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.request.AdminGrantAccessRequest;
import com.vsatcompass.api.dto.request.AdminRevokeAccessRequest;
import com.vsatcompass.api.dto.request.AdminTransactionActionRequest;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.UserExamAccessResponse;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.PaymentService;
import com.vsatcompass.api.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Tag(name = "Admin-Entitlements", description = "Quản lý cấp quyền đề thi và giao dịch (Super Admin)")
public class AdminEntitlementController {

    private final EntitlementService entitlementService;
    private final PaymentService paymentService;

    @PostMapping("/entitlements/grant")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Manually grant exam or package access to user")
    public ResponseEntity<ApiResponse<List<UserExamAccessResponse>>> grant(
            @Valid @RequestBody AdminGrantAccessRequest request) {
        List<UserExamAccessResponse> granted = entitlementService.adminManualGrant(
                SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity.ok(ApiResponse.success(granted, "Đã cấp quyền truy cập đề thi"));
    }

    @PostMapping("/entitlements/revoke")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Revoke user exam access")
    public ResponseEntity<ApiResponse<Void>> revoke(
            @Valid @RequestBody AdminRevokeAccessRequest request) {
        entitlementService.revokeExamAccess(request.getUserId(), request.getExamId());
        return ResponseEntity.ok(ApiResponse.success(null, "Đã thu hồi quyền truy cập"));
    }

    @GetMapping("/entitlements/users/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "List all exam entitlements for a user")
    public ResponseEntity<ApiResponse<List<UserExamAccessResponse>>> listUserAccess(
            @PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(entitlementService.listUserAccess(userId)));
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "List transactions (admin)")
    public ResponseEntity<ApiResponse<Page<TransactionResponse>>> listTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                entitlementService.listAdminTransactions(status, pageable)));
    }

    @PostMapping("/transactions/{id}/approve")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Manually approve pending/manual-review transaction and grant access")
    public ResponseEntity<ApiResponse<TransactionResponse>> approveTransaction(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) AdminTransactionActionRequest request) {
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.adminApproveTransaction(SecurityUtils.getCurrentUserId(), id, note),
                "Đã duyệt giao dịch và cấp quyền"));
    }

    @PostMapping("/transactions/{id}/reject")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Manually reject pending/manual-review transaction")
    public ResponseEntity<ApiResponse<TransactionResponse>> rejectTransaction(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) AdminTransactionActionRequest request) {
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.adminRejectTransaction(SecurityUtils.getCurrentUserId(), id, note),
                "Đã từ chối giao dịch"));
    }
}
