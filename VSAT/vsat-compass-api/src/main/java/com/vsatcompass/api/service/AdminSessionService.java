package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.AdminSessionDetailResponse;
import com.vsatcompass.api.dto.response.AdminSessionSummaryResponse;
import com.vsatcompass.api.entity.enums.SessionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AdminSessionService {

    Page<AdminSessionSummaryResponse> listSessions(
            Long examWindowId,
            Long examId,
            SessionStatus status,
            Integer minViolations,
            String keyword,
            Pageable pageable
    );

    AdminSessionDetailResponse getSessionDetail(Long sessionId);

    byte[] exportSessionsExcel(Long examWindowId, Long examId, SessionStatus status);

    byte[] exportSessionsCsv(Long examWindowId, Long examId, SessionStatus status);
}
