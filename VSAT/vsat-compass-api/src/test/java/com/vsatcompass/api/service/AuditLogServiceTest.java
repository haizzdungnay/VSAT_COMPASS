package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.AuditLogResponse;
import com.vsatcompass.api.entity.AuditLog;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.repository.AuditLogRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.impl.AuditLogServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuditLogService — P0-2 audit trail persistence & admin listing")
class AuditLogServiceTest {

    @Mock AuditLogRepository auditLogRepository;
    @Mock UserRepository userRepository;

    @InjectMocks AuditLogServiceImpl auditLogService;

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("record captures actor, normalized entityType, old/new JSONB maps, IP and User-Agent from request context")
    void record_capturesRequestMetadata() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.42");
        req.addHeader("User-Agent", "Mozilla/5.0 VsatTest");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        auditLogService.record(
                10L,
                AuditAction.APPROVE_TX,
                "transaction",
                55L,
                Map.of("status", "PENDING"),
                Map.of("status", "COMPLETED"),
                "Manual approval");

        ArgumentCaptor<AuditLog> cap = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).saveAndFlush(cap.capture());
        AuditLog saved = cap.getValue();
        assertThat(saved.getActorUserId()).isEqualTo(10L);
        assertThat(saved.getAction()).isEqualTo(AuditAction.APPROVE_TX);
        assertThat(saved.getEntityType()).isEqualTo("TRANSACTION");
        assertThat(saved.getEntityId()).isEqualTo(55L);
        assertThat(saved.getOldValue()).containsEntry("status", "PENDING");
        assertThat(saved.getNewValue()).containsEntry("status", "COMPLETED");
        assertThat(saved.getIpAddress()).isEqualTo("198.51.100.42");
        assertThat(saved.getUserAgent()).isEqualTo("Mozilla/5.0 VsatTest");
        assertThat(saved.getDescription()).isEqualTo("Manual approval");
    }

    @Test
    @DisplayName("record succeeds cleanly without HTTP request context and swallows persistence errors without crashing business flow")
    void record_noRequestContextAndExceptionSafe() {
        RequestContextHolder.resetRequestAttributes();
        when(auditLogRepository.saveAndFlush(any(AuditLog.class))).thenThrow(new RuntimeException("DB unavailable"));

        assertThatCode(() -> auditLogService.record(
                1L,
                AuditAction.GRANT_ACCESS,
                "ENTITLEMENT",
                99L,
                null,
                Map.of("examId", 7L),
                "Grant"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("P0-1: record overloads do NOT carry @Transactional so inner REQUIRES_NEW rollback never leaks to outer business tx")
    void record_hasNoTransactionalAnnotation() throws NoSuchMethodException {
        var m1 = AuditLogServiceImpl.class.getMethod("record",
                Long.class, AuditAction.class, String.class, Long.class, Map.class, Map.class, String.class);
        var m2 = AuditLogServiceImpl.class.getMethod("record",
                AuditAction.class, String.class, Long.class, Map.class, Map.class, String.class);
        assertThat(m1.isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isFalse();
        assertThat(m2.isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isFalse();
    }

    @Test
    @DisplayName("listAuditLogs batch-enriches actor email and full name")
    @SuppressWarnings("unchecked")
    void listAuditLogs_batchEnrichesActors() {
        AuditLog logEntry = AuditLog.builder()
                .id(100L)
                .actorUserId(1L)
                .action(AuditAction.ASSIGN_ROLE)
                .entityType("USER")
                .entityId(22L)
                .oldValue(Map.of("role", "STUDENT"))
                .newValue(Map.of("role", "CONTENT_ADMIN"))
                .description("Promoted user")
                .createdAt(OffsetDateTime.now())
                .build();
        User admin = User.builder().id(1L).email("super@vsat.vn").fullName("Super Admin").build();

        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(logEntry), PageRequest.of(0, 20), 1));
        when(userRepository.findAllById(Set.of(1L))).thenReturn(List.of(admin));

        Page<AuditLogResponse> page = auditLogService.listAuditLogs(
                AuditAction.ASSIGN_ROLE, "user", 1L, PageRequest.of(0, 20));

        assertThat(page.getTotalElements()).isEqualTo(1);
        AuditLogResponse dto = page.getContent().get(0);
        assertThat(dto.getId()).isEqualTo(100L);
        assertThat(dto.getActorEmail()).isEqualTo("super@vsat.vn");
        assertThat(dto.getActorFullName()).isEqualTo("Super Admin");
        assertThat(dto.getAction()).isEqualTo(AuditAction.ASSIGN_ROLE);
        assertThat(dto.getEntityType()).isEqualTo("USER");
    }

    @Test
    @DisplayName("V24 Flyway migration exists on classpath with audit_action enum extensions and received_amount column")
    void v24Migration_existsAndDefinesExpectedDdl() throws Exception {
        ClassPathResource migration = new ClassPathResource(
                "db/migration/V24__audit_logs_and_commerce_hardening.sql");
        assertThat(migration.exists()).isTrue();
        String sql = migration.getContentAsString(StandardCharsets.UTF_8);
        assertThat(sql).contains("GRANT_ACCESS", "REVOKE_ACCESS", "APPROVE_TX", "REJECT_TX",
                "RELEASE_RESULTS", "DELETE_ACCOUNT", "LOGIN_FAILED", "MEDIA_UPLOAD");
        assertThat(sql).contains("received_amount");
        assertThat(sql).contains("idx_exam_sessions_user_exam_status");
        assertThat(sql).contains("idx_audit_logs_created_at");
    }
}
