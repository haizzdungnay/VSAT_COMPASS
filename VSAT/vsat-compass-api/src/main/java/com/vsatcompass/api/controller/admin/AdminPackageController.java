package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.dto.response.PackageSummaryResponse;
import com.vsatcompass.api.service.PackageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/packages")
@RequiredArgsConstructor
@Tag(name = "Admin-Packages", description = "Quản lý gói đề thi")
public class AdminPackageController {

    private final PackageService packageService;

    @GetMapping
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN','SUPER_ADMIN')")
    @Operation(summary = "List all packages (admin)")
    public ResponseEntity<ApiResponse<Page<PackageSummaryResponse>>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(packageService.listAdminPackages(pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN','SUPER_ADMIN')")
    @Operation(summary = "Get package detail (admin)")
    public ResponseEntity<ApiResponse<PackageDetailResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(packageService.getAdminPackage(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN','SUPER_ADMIN')")
    @Operation(summary = "Create exam package")
    public ResponseEntity<ApiResponse<PackageDetailResponse>> create(
            @Valid @RequestBody AdminPackageCreateRequest request) {
        PackageDetailResponse created = packageService.createPackage(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Đã tạo gói đề thi"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN','SUPER_ADMIN')")
    @Operation(summary = "Update exam package")
    public ResponseEntity<ApiResponse<PackageDetailResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody AdminPackageUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(packageService.updatePackage(id, request)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN','SUPER_ADMIN')")
    @Operation(summary = "Activate or deactivate exam package")
    public ResponseEntity<ApiResponse<PackageDetailResponse>> setStatus(
            @PathVariable Long id,
            @RequestParam boolean active) {
        return ResponseEntity.ok(ApiResponse.success(packageService.setPackageActive(id, active)));
    }
}
