package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.ScoringProfileResponse;
import com.vsatcompass.api.entity.ScoringProfile;
import com.vsatcompass.api.repository.ScoringProfileRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/scoring-profiles")
@RequiredArgsConstructor
@Tag(name = "Admin-Scoring-Profiles", description = "V-SAT Scoring Profiles")
public class AdminScoringProfileController {

    private final ScoringProfileRepository scoringProfileRepository;

    @GetMapping
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "SP-ADM-01: List active V-SAT scoring profiles")
    public ResponseEntity<ApiResponse<List<ScoringProfileResponse>>> list() {
        List<ScoringProfileResponse> result = scoringProfileRepository.findByIsActiveTrueOrderByIdAsc()
                .stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    private ScoringProfileResponse toResponse(ScoringProfile sp) {
        return ScoringProfileResponse.builder()
                .id(sp.getId())
                .code(sp.getCode())
                .name(sp.getName())
                .maxRawScore(sp.getMaxRawScore())
                .rules(sp.getRules())
                .scaledMethod(sp.getScaledMethod())
                .version(sp.getVersion())
                .isActive(sp.getIsActive())
                .build();
    }
}
