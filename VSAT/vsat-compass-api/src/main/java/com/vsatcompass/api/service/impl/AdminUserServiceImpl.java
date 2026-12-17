package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.UpdateUserRoleRequest;
import com.vsatcompass.api.dto.response.UserSummaryResponse;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.RefreshTokenRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AdminUserService;
import com.vsatcompass.api.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserServiceImpl implements AdminUserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public Page<UserSummaryResponse> listUsers(
            UserRole role,
            UserStatus status,
            String keyword,
            Pageable pageable
    ) {
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return userRepository.findAll(buildUserFilter(role, status, normalizedKeyword), pageable)
                .map(this::toSummary);
    }

    private Specification<User> buildUserFilter(UserRole role, UserStatus status, String keyword) {
        Specification<User> spec = Specification.where(null);

        if (role != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("role"), role));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("fullName")), pattern),
                    cb.like(cb.lower(root.get("email")), pattern)
            ));
        }

        return spec;
    }

    @Override
    @Transactional
    public UserSummaryResponse updateRole(Long userId, UpdateUserRoleRequest request, Long actorUserId) {
        User user = loadUser(userId);
        UserRole previousRole = user.getRole();
        UserRole newRole = request.getRole();

        if (user.getRole() == UserRole.SUPER_ADMIN
                && user.getStatus() == UserStatus.ACTIVE
                && newRole != UserRole.SUPER_ADMIN) {
            long activeSuperAdminCount = userRepository.countByRoleAndStatus(UserRole.SUPER_ADMIN, UserStatus.ACTIVE);
            if (activeSuperAdminCount <= 1) {
                throw AppException.invalidState("Không thể hạ quyền Super Admin cuối cùng");
            }
        }

        user.setRole(newRole);
        User saved = userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(userId);
        log.info("Admin {} updated role for user {} from {} to {}", actorUserId, userId, previousRole, newRole);
        if (auditLogService != null) {
            auditLogService.record(
                    actorUserId,
                    AuditAction.ASSIGN_ROLE,
                    "USER",
                    saved.getId(),
                    Map.of("role", previousRole != null ? previousRole.name() : ""),
                    Map.of("role", newRole.name(), "email", saved.getEmail()),
                    "Cập nhật vai trò người dùng"
            );
        }
        return toSummary(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = "leaderboard", allEntries = true)
    public void lockUser(Long userId, Long actorUserId) {
        if (userId.equals(actorUserId)) {
            throw AppException.badRequest("Không thể khoá tài khoản của chính bạn");
        }
        User user = loadUser(userId);
        UserStatus previousStatus = user.getStatus();
        user.setStatus(UserStatus.LOCKED);
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(userId);
        log.info("Admin {} locked user {} (previousStatus={})", actorUserId, userId, previousStatus);
        if (auditLogService != null) {
            auditLogService.record(
                    actorUserId,
                    AuditAction.LOCK,
                    "USER",
                    user.getId(),
                    Map.of("status", previousStatus != null ? previousStatus.name() : ""),
                    Map.of("status", UserStatus.LOCKED.name(), "email", user.getEmail()),
                    "Khóa tài khoản người dùng"
            );
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = "leaderboard", allEntries = true)
    public void unlockUser(Long userId, Long actorUserId) {
        User user = loadUser(userId);
        if (user.getStatus() == UserStatus.DEACTIVATED || user.getDeletedAt() != null) {
            throw AppException.invalidState("Không thể mở khóa tài khoản đã bị xóa/vô hiệu hóa vĩnh viễn");
        }
        UserStatus previousStatus = user.getStatus();
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);
        log.info("Admin {} unlocked user {} (previousStatus={})", actorUserId, userId, previousStatus);
        if (auditLogService != null) {
            auditLogService.record(
                    actorUserId,
                    AuditAction.UNLOCK,
                    "USER",
                    user.getId(),
                    Map.of("status", previousStatus != null ? previousStatus.name() : ""),
                    Map.of("status", UserStatus.ACTIVE.name(), "email", user.getEmail()),
                    "Mở khóa tài khoản người dùng"
            );
        }
    }

    private User loadUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> AppException.notFound("User", userId));
    }

    private UserSummaryResponse toSummary(User user) {
        return UserSummaryResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole())
                .status(user.getStatus())
                .avatarUrl(user.getAvatarUrl())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .build();
    }
}
