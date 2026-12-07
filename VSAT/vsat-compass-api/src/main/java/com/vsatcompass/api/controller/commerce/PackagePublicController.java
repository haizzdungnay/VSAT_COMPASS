package com.vsatcompass.api.controller.commerce;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.dto.response.PackageSummaryResponse;
import com.vsatcompass.api.service.PackageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/packages")
@RequiredArgsConstructor
@Tag(name = "Packages", description = "Active exam packages (public read-only API)")
public class PackagePublicController {

    private final PackageService packageService;

    @GetMapping
    @Operation(summary = "List active exam packages")
    public ResponseEntity<ApiResponse<List<PackageSummaryResponse>>> listActive() {
        return ResponseEntity.ok(ApiResponse.success(packageService.listActivePackages()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get active exam package detail")
    public ResponseEntity<ApiResponse<PackageDetailResponse>> getActive(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(packageService.getActivePackage(id)));
    }
}
