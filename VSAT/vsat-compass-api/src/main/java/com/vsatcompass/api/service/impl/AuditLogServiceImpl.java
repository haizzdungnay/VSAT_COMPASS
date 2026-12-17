package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.AuditLogResponse;
import com.vsatcompass.api.entity.AuditLog;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.repository.AuditLogRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.util.SecurityUtils;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private static final int MAX_ENTITY_TYPE_LEN = 50;
    private static final int MAX_IP_LEN = 45;
    private static final int MAX_USER_AGENT_LEN = 500;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    @Override
    public void record(
            Long actorUserId,
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    ) {
        if (action == null || entityType == null || entityType.isBlank()) {
            return;
        }
        try {
            String normalizedEntityType = truncate(entityType.trim().toUpperCase(Locale.ROOT), MAX_ENTITY_TYPE_LEN);
            RequestMeta meta = extractRequestMeta();
            AuditLog entry = AuditLog.builder()
                    .actorUserId(actorUserId)
                    .action(action)
                    .entityType(normalizedEntityType)
                    .entityId(entityId)
                    .oldValue(oldValue)
                    .newValue(newValue)
                    .ipAddress(meta.ipAddress())
                    .userAgent(meta.userAgent())
                    .description(description)
                    .build();
            if (transactionManager != null) {
                TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
                txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                txTemplate.executeWithoutResult(status -> auditLogRepository.saveAndFlush(entry));
            } else {
                auditLogRepository.saveAndFlush(entry);
            }
        } catch (Exception ex) {
            log.warn("Failed to persist audit log (action={}, entityType={}, entityId={}): {}",
                    action, entityType, entityId, ex.getMessage());
        }
    }

    @Override
    public void record(
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    ) {
        record(SecurityUtils.getCurrentUserId(), action, entityType, entityId, oldValue, newValue, description);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditLogResponse> listAuditLogs(
            AuditAction action,
            String entityType,
            Long actorUserId,
            Pageable pageable
    ) {
        String normalizedEntityType = (entityType != null && !entityType.isBlank())
                ? entityType.trim().toUpperCase(Locale.ROOT)
                : null;

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (normalizedEntityType != null) {
                predicates.add(cb.equal(root.get("entityType"), normalizedEntityType));
            }
            if (actorUserId != null) {
                predicates.add(cb.equal(root.get("actorUserId"), actorUserId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                        Sort.by(Sort.Direction.DESC, "createdAt", "id"));

        Page<AuditLog> page = auditLogRepository.findAll(spec, effectivePageable);
        if (page.isEmpty()) {
            return Page.empty(effectivePageable);
        }

        Set<Long> actorIds = page.getContent().stream()
                .map(AuditLog::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, User> actorsById = actorIds.isEmpty()
                ? Collections.emptyMap()
                : userRepository.findAllById(actorIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

        List<AuditLogResponse> content = page.getContent().stream()
                .map(logEntry -> toResponse(logEntry, actorsById.get(logEntry.getActorUserId())))
                .toList();

        return new PageImpl<>(content, effectivePageable, page.getTotalElements());
    }

    private AuditLogResponse toResponse(AuditLog entry, User actor) {
        return AuditLogResponse.builder()
                .id(entry.getId())
                .actorUserId(entry.getActorUserId())
                .actorEmail(actor != null ? actor.getEmail() : null)
                .actorFullName(actor != null ? actor.getFullName() : null)
                .action(entry.getAction())
                .entityType(entry.getEntityType())
                .entityId(entry.getEntityId())
                .oldValue(entry.getOldValue())
                .newValue(entry.getNewValue())
                .ipAddress(entry.getIpAddress())
                .userAgent(entry.getUserAgent())
                .description(entry.getDescription())
                .createdAt(entry.getCreatedAt())
                .build();
    }

    private RequestMeta extractRequestMeta() {
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes servletAttrs) {
                HttpServletRequest request = servletAttrs.getRequest();
                String ip = truncate(request.getRemoteAddr(), MAX_IP_LEN);
                String ua = truncate(request.getHeader("User-Agent"), MAX_USER_AGENT_LEN);
                return new RequestMeta(ip, ua);
            }
        } catch (Exception ignored) {
            // Optional outside HTTP request thread (e.g. schedulers or unit tests)
        }
        return new RequestMeta(null, null);
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private record RequestMeta(String ipAddress, String userAgent) {}
}
