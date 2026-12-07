package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.dto.response.PackageSummaryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PackageService {

    List<PackageSummaryResponse> listActivePackages();

    PackageDetailResponse getActivePackage(Long id);

    Page<PackageSummaryResponse> listAdminPackages(Pageable pageable);

    PackageDetailResponse getAdminPackage(Long id);

    PackageDetailResponse createPackage(AdminPackageCreateRequest request);

    PackageDetailResponse updatePackage(Long id, AdminPackageUpdateRequest request);

    PackageDetailResponse setPackageActive(Long id, boolean active);
}
