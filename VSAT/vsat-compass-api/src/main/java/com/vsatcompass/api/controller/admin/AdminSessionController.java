package com.vsatcompass.api.controller.admin;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.AdminSessionDetailResponse;
import com.vsatcompass.api.dto.response.AdminSessionSummaryResponse;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.AdminSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/sessions")
@RequiredArgsConstructor
@Tag(name = "Admin-Sessions", description = "Giám sát phiên thi, log proctoring và xuất bảng điểm")
public class AdminSessionController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv; charset=UTF-8");

    private final AdminSessionService adminSessionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Danh sách phiên thi kèm bộ lọc ca thi, đề thi, trạng thái, vi phạm")
    public ResponseEntity<ApiResponse<Page<AdminSessionSummaryResponse>>> listSessions(
            @RequestParam(required = false) Long examWindowId,
            @RequestParam(required = false) Long examId,
            @RequestParam(required = false) SessionStatus status,
            @RequestParam(required = false) Integer minViolations,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        Page<AdminSessionSummaryResponse> result = adminSessionService.listSessions(
                examWindowId, examId, status, minViolations, q, pageable);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Chi tiết phiên thi và nhật ký giám sát chống gian lận (proctoring_logs)")
    public ResponseEntity<ApiResponse<AdminSessionDetailResponse>> getSessionDetail(@PathVariable Long id) {
        AdminSessionDetailResponse result = adminSessionService.getSessionDetail(id);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Xuất bảng điểm phiên thi ra Excel (.xlsx) hoặc CSV (.csv)")
    public ResponseEntity<byte[]> exportSessions(
            @RequestParam(defaultValue = "xlsx") String format,
            @RequestParam(required = false) Long examWindowId,
            @RequestParam(required = false) Long examId,
            @RequestParam(required = false) SessionStatus status
    ) {
        String fmt = format != null ? format.trim().toLowerCase() : "xlsx";
        if ("xlsx".equals(fmt)) {
            byte[] bytes = adminSessionService.exportSessionsExcel(examWindowId, examId, status);
            return ResponseEntity.ok()
                    .contentType(XLSX_MEDIA_TYPE)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"vsat_sessions_export.xlsx\"")
                    .body(bytes);
        }
        if ("csv".equals(fmt)) {
            byte[] bytes = adminSessionService.exportSessionsCsv(examWindowId, examId, status);
            return ResponseEntity.ok()
                    .contentType(CSV_MEDIA_TYPE)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"vsat_sessions_export.csv\"")
                    .body(bytes);
        }
        throw AppException.badRequest("Định dạng xuất không hợp lệ: " + format + ". Chỉ hỗ trợ xlsx hoặc csv");
    }
}
