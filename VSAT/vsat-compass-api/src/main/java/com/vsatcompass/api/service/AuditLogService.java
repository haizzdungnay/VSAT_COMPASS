package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.AuditLogResponse;
import com.vsatcompass.api.entity.enums.AuditAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;

public interface AuditLogService {

    void record(
            Long actorUserId,
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    );

    void record(
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    );

    Page<AuditLogResponse> listAuditLogs(
            AuditAction action,
            String entityType,
            Long actorUserId,
            Pageable pageable
    );
}
