package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.config.AuthProperties;
import com.vsatcompass.api.dto.request.AuthRequest;
import com.vsatcompass.api.dto.response.AuthResponse;
import com.vsatcompass.api.entity.EmailVerificationToken;
import com.vsatcompass.api.entity.PasswordResetToken;
import com.vsatcompass.api.entity.RefreshToken;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.GenderType;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.mapper.UserMapper;
import com.vsatcompass.api.repository.EmailVerificationTokenRepository;
import com.vsatcompass.api.repository.PasswordResetTokenRepository;
import com.vsatcompass.api.repository.RefreshTokenRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.service.AuthService;
import com.vsatcompass.api.service.EmailService;
import com.vsatcompass.api.service.GoogleTokenVerifier;
import com.vsatcompass.api.service.media.MediaUrlValidator;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$10$CMuCUmiHOoGa20tx96R20e8JZgaCThRwYJxWNCU3anO1QecLhCXcW";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final UserMapper userMapper;

    @Autowired(required = false)
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired(required = false)
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private GoogleTokenVerifier googleTokenVerifier;

    @Autowired(required = false)
    private MediaUrlValidator mediaUrlValidator;

    private MediaUrlValidator urlValidator() {
        return mediaUrlValidator != null ? mediaUrlValidator : MediaUrlValidator.defaultValidator();
    }

    @Autowired(required = false)
    private AuthProperties authProperties;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    @Autowired(required = false)
    private CacheManager cacheManager;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    private Executor asyncEmailExecutor = new ThreadPoolExecutor(
            2,
            4,
            60L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100),
            (task, executor) -> {
                log.warn("Async email executor queue saturated; falling back to caller thread execution");
                if (!executor.isShutdown()) {
                    task.run();
                }
            });

    @PreDestroy
    void shutdownEmailExecutor() {
        if (asyncEmailExecutor instanceof ExecutorService es) {
            es.shutdown();
        }
    }

    @Override
    @Transactional
    public AuthResponse.TokenPair register(AuthRequest.Register request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase();
        // Check email exists
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw AppException.authEmailTaken();
        }

        // Create user
        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone())
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .build();

        user = userRepository.save(user);
        log.info("New user registered: {} (id={})", user.getEmail(), user.getId());

        if (authProperties != null
                && authProperties.isAutoSendVerificationOnRegister()
                && emailVerificationTokenRepository != null
                && emailService != null) {
            scheduleInitialVerificationOtp(user);
        }

        return generateTokenPair(user, null);
    }

    @Override
    @Transactional
    public AuthResponse.TokenPair login(AuthRequest.Login request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();
        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);

        // Verify password FIRST (using constant dummy BCrypt hash when absent) to prevent timing/existence & status leaks
        String hashToVerify = userOpt
                .map(User::getPasswordHash)
                .filter(h -> !isBlank(h))
                .orElse(DUMMY_BCRYPT_HASH);
        boolean passwordValid = passwordEncoder.matches(request.getPassword(), hashToVerify);

        if (userOpt.isEmpty() || !passwordValid) {
            Long failedUserId = userOpt.map(User::getId).orElse(null);
            recordAudit(failedUserId, AuditAction.LOGIN_FAILED, "USER", failedUserId,
                    null, Map.of("email", normalizedEmail), "Đăng nhập thất bại do sai thông tin xác thực");
            throw AppException.authInvalidCredentials();
        }

        User user = userOpt.get();

        // Check status only AFTER verifying credentials
        if (user.getStatus() == UserStatus.LOCKED) {
            recordAudit(user.getId(), AuditAction.LOGIN_FAILED, "USER", user.getId(),
                    null, Map.of("reason", "LOCKED"), "Đăng nhập bị từ chối: tài khoản bị khóa");
            throw AppException.forbidden("Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.");
        }
        if (user.getStatus() == UserStatus.DEACTIVATED || user.getStatus() == UserStatus.SUSPENDED) {
            recordAudit(user.getId(), AuditAction.LOGIN_FAILED, "USER", user.getId(),
                    null, Map.of("reason", user.getStatus().name()), "Đăng nhập bị từ chối: tài khoản vô hiệu hóa/tạm ngưng");
            throw AppException.forbidden("Tài khoản đã bị vô hiệu hóa hoặc tạm ngưng.");
        }

        // Update last login and flush immediately so concurrent logins lock users before refresh_tokens FK
        user.setLastLoginAt(OffsetDateTime.now());
        userRepository.saveAndFlush(user);

        log.info("User logged in: {} (id={})", user.getEmail(), user.getId());
        recordAuditAfterCommit(user.getId(), AuditAction.LOGIN, "USER", user.getId(),
                null, Map.of("method", "PASSWORD"), "Đăng nhập thành công");
        return generateTokenPair(user, request.getDeviceInfo());
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public AuthResponse.TokenPair refreshToken(AuthRequest.RefreshToken request) {
        String tokenHash = hashRefreshToken(request.getRefreshToken());
        // Validate refresh token in DB with row-level lock to prevent concurrent refresh races
        RefreshToken storedToken = refreshTokenRepository
                .findByTokenForUpdate(tokenHash)
                .orElseThrow(() -> AppException.authRefreshInvalid());

        User user = storedToken.getUser();

        // Reuse detection: if an already-revoked token is replayed, revoke the user's entire token family
        if (Boolean.TRUE.equals(storedToken.getRevoked())) {
            refreshTokenRepository.revokeAllByUserId(user.getId());
            log.warn("Refresh token replay detected for userId={}; revoked all tokens", user.getId());
            throw AppException.authRefreshInvalid();
        }

        // Check expiration
        if (storedToken.getExpiresAt().isBefore(OffsetDateTime.now())) {
            refreshTokenRepository.revokeByToken(tokenHash);
            throw AppException.authRefreshInvalid();
        }

        // Enforce account status on refresh
        if (user.getStatus() != UserStatus.ACTIVE) {
            refreshTokenRepository.revokeAllByUserId(user.getId());
            throw AppException.forbidden("Tài khoản đã bị khóa hoặc vô hiệu hóa.");
        }

        // Revoke old token
        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        // Generate new pair
        return generateTokenPair(user, storedToken.getDeviceInfo());
    }

    @Override
    @Transactional
    public void logout(AuthRequest.RefreshToken request) {
        refreshTokenRepository.revokeByToken(hashRefreshToken(request.getRefreshToken()));
        log.info("User logged out, token revoked");
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse.UserInfo getMe(Long userId) {
        User user = findUserById(userId);
        return userMapper.toUserInfo(user);
    }

    @Override
    @Transactional
    public AuthResponse.UserInfo updateProfile(Long userId, AuthRequest.UpdateProfile request) {
        User user = findUserById(userId);

        boolean leaderboardProfileChanged = false;
        if (request.getEmail() != null) {
            String normalizedEmail = request.getEmail().toLowerCase().trim();
            if (normalizedEmail.isBlank()) {
                throw AppException.badRequest("Email khong duoc de trong");
            }
            if (!normalizedEmail.equals(user.getEmail())) {
                if (isBlank(request.getCurrentPassword())) {
                    throw AppException.badRequest("Vui lòng nhập mật khẩu hiện tại để thay đổi email");
                }
                if (isBlank(user.getPasswordHash())
                        || !passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
                    throw AppException.forbidden("Mật khẩu hiện tại không chính xác hoặc tài khoản không hỗ trợ đổi email bằng mật khẩu");
                }
                if (userRepository.existsByEmail(normalizedEmail)) {
                    throw AppException.authEmailTaken();
                }
                user.setEmail(normalizedEmail);
                user.setEmailVerified(false);
                user.setGoogleSub(null);
                OffsetDateTime now = OffsetDateTime.now();
                if (emailVerificationTokenRepository != null) {
                    emailVerificationTokenRepository.invalidateAllUnusedByUserId(userId, now);
                }
                if (passwordResetTokenRepository != null) {
                    passwordResetTokenRepository.invalidateAllUnusedByUserId(userId, now);
                }
            }
        }
        if (request.getFullName() != null) {
            String trimmedName = request.getFullName().trim();
            if (!Objects.equals(trimmedName, user.getFullName())) {
                leaderboardProfileChanged = true;
            }
            user.setFullName(trimmedName);
        }
        if (request.getPhone() != null) user.setPhone(request.getPhone());
        if (request.getAvatarUrl() != null) {
            String normalizedAvatar = urlValidator().validateAndNormalizeAvatarUrl(request.getAvatarUrl());
            if (!Objects.equals(normalizedAvatar, user.getAvatarUrl())) {
                leaderboardProfileChanged = true;
            }
            user.setAvatarUrl(normalizedAvatar);
        }
        if (request.getGender() != null) {
            try {
                user.setGender(GenderType.valueOf(request.getGender()));
            } catch (IllegalArgumentException e) {
                throw AppException.badRequest("Giới tính không hợp lệ. Chọn: MALE, FEMALE, OTHER");
            }
        }
        if (request.getDateOfBirth() != null) {
            try {
                user.setDateOfBirth(LocalDate.parse(request.getDateOfBirth()));
            } catch (Exception e) {
                throw AppException.badRequest("Ngày sinh không hợp lệ. Format: yyyy-MM-dd");
            }
        }

        user = userRepository.save(user);
        if (leaderboardProfileChanged) {
            evictLeaderboardCacheAfterCommit();
        }
        return userMapper.toUserInfo(user);
    }

    @Override
    @Transactional
    public void changePassword(Long userId, AuthRequest.ChangePassword request) {
        User user = findUserById(userId);

        if (!passwordEncoder.matches(request.getOldPassword(), user.getPasswordHash())) {
            throw AppException.badRequest("Mật khẩu cũ không đúng");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Revoke all refresh tokens (force re-login on other devices)
        refreshTokenRepository.revokeAllByUserId(userId);
        log.info("Password changed for user id={}, all tokens revoked", userId);
        recordAuditAfterCommit(userId, AuditAction.PASSWORD_CHANGE, "USER", userId,
                null, Map.of("tokensRevoked", true), "Người dùng đổi mật khẩu");
    }

    @Override
    public void forgotPassword(AuthRequest.ForgotPassword request) {
        if (request == null || isBlank(request.getEmail()) || passwordResetTokenRepository == null) {
            return;
        }
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        PendingEmailDispatch dispatch = executeInTransaction(() -> {
            Optional<User> maybeUser = userRepository.findByEmailForUpdate(normalizedEmail);
            if (maybeUser.isEmpty()) {
                return null;
            }
            User user = maybeUser.get();
            if (user.getStatus() != UserStatus.ACTIVE) {
                return null;
            }

            OffsetDateTime now = OffsetDateTime.now();
            int cooldownSec = authProperties != null ? Math.max(0, authProperties.getTokenCooldownSeconds()) : 60;
            int maxPerHour = authProperties != null ? Math.max(1, authProperties.getTokenMaxPerHour()) : 5;
            int ttlMinutes = authProperties != null ? Math.max(1, authProperties.getPasswordResetTtlMinutes()) : 15;

            if (cooldownSec > 0) {
                Optional<PasswordResetToken> latest = passwordResetTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId());
                if (latest.isPresent() && latest.get().getCreatedAt() != null
                        && Duration.between(latest.get().getCreatedAt(), now).getSeconds() < cooldownSec) {
                    log.debug("Password reset suppressed by cooldown for userId={}", user.getId());
                    return null;
                }
            }
            if (passwordResetTokenRepository.countByUserIdAndCreatedAtAfter(user.getId(), now.minusHours(1)) >= maxPerHour) {
                log.warn("Password reset hourly cap reached for userId={}", user.getId());
                return null;
            }

            passwordResetTokenRepository.invalidateAllUnusedByUserId(user.getId(), now);
            String rawToken = generateUrlToken(32);
            PasswordResetToken tokenEntity = PasswordResetToken.builder()
                    .userId(user.getId())
                    .tokenHash(hashRefreshToken(rawToken))
                    .expiresAt(now.plusMinutes(ttlMinutes))
                    .build();
            passwordResetTokenRepository.save(tokenEntity);
            return new PendingEmailDispatch(null, user.getEmail(), user.getFullName(), rawToken, ttlMinutes);
        });

        if (dispatch != null && emailService != null) {
            asyncEmailExecutor.execute(() -> {
                try {
                    emailService.sendPasswordReset(
                            dispatch.email(), dispatch.fullName(), dispatch.secret(), dispatch.ttlMinutes());
                } catch (Exception ex) {
                    // Keep forgotPassword anti-enumeration silent even if email delivery fails
                    log.error("Failed to dispatch password reset email: {}", ex.getMessage());
                }
            });
        }
    }

    @Override
    @Transactional
    public void resetPassword(AuthRequest.ResetPassword request) {
        if (passwordResetTokenRepository == null) {
            throw AppException.serviceUnavailable("Tính năng đặt lại mật khẩu chưa sẵn sàng");
        }
        String tokenHash = hashRefreshToken(request.getToken().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> AppException.badRequest("Liên kết đặt lại mật khẩu không hợp lệ hoặc đã hết hạn"));

        OffsetDateTime now = OffsetDateTime.now();
        if (resetToken.getUsedAt() != null || !resetToken.getExpiresAt().isAfter(now)) {
            throw AppException.badRequest("Liên kết đặt lại mật khẩu không hợp lệ hoặc đã hết hạn");
        }

        User user = findUserById(resetToken.getUserId());
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw AppException.badRequest("Tài khoản hiện không thể đặt lại mật khẩu");
        }

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);
        passwordResetTokenRepository.invalidateAllUnusedByUserId(user.getId(), now);

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(user.getId());
        log.info("Password reset completed for userId={}, all refresh tokens revoked", user.getId());
        recordAuditAfterCommit(user.getId(), AuditAction.PASSWORD_RESET, "USER", user.getId(),
                null, Map.of("tokensRevoked", true), "Đặt lại mật khẩu qua token thành công");
    }

    @Override
    public void sendEmailVerification(Long userId) {
        if (emailVerificationTokenRepository == null) {
            throw AppException.serviceUnavailable("Tính năng xác thực email chưa sẵn sàng");
        }
        if (emailService == null) {
            throw AppException.serviceUnavailable("Dịch vụ email chưa được cấu hình");
        }
        PendingEmailDispatch dispatch = executeInTransaction(() -> {
            User user = userRepository.findByIdForUpdate(userId)
                    .orElseThrow(() -> AppException.notFound("User", userId));
            if (user.getStatus() != UserStatus.ACTIVE) {
                throw AppException.forbidden("Tài khoản đã bị khóa hoặc vô hiệu hóa.");
            }
            if (Boolean.TRUE.equals(user.getEmailVerified())) {
                throw AppException.conflict("Email của bạn đã được xác thực trước đó");
            }

            OffsetDateTime now = OffsetDateTime.now();
            int cooldownSec = authProperties != null ? Math.max(0, authProperties.getTokenCooldownSeconds()) : 60;
            int maxPerHour = authProperties != null ? Math.max(1, authProperties.getTokenMaxPerHour()) : 5;
            int ttlMinutes = authProperties != null ? Math.max(1, authProperties.getEmailVerifyTtlMinutes()) : 15;

            if (cooldownSec > 0) {
                Optional<EmailVerificationToken> latest =
                        emailVerificationTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(userId);
                if (latest.isPresent() && latest.get().getCreatedAt() != null
                        && Duration.between(latest.get().getCreatedAt(), now).getSeconds() < cooldownSec) {
                    throw AppException.rateLimitExceeded();
                }
            }
            if (emailVerificationTokenRepository.countByUserIdAndCreatedAtAfter(userId, now.minusHours(1)) >= maxPerHour) {
                throw AppException.rateLimitExceeded();
            }

            emailVerificationTokenRepository.invalidateAllUnusedByUserId(userId, now);
            String otp = generateNumericOtp();
            EmailVerificationToken token = EmailVerificationToken.builder()
                    .userId(userId)
                    .email(user.getEmail())
                    .codeHash(hashOtp(userId, user.getEmail(), otp))
                    .attempts(0)
                    .expiresAt(now.plusMinutes(ttlMinutes))
                    .build();
            EmailVerificationToken saved = emailVerificationTokenRepository.save(token);
            return new PendingEmailDispatch(saved.getId(), user.getEmail(), user.getFullName(), otp, ttlMinutes);
        });

        try {
            emailService.sendEmailVerificationOtp(
                    dispatch.email(), dispatch.fullName(), dispatch.secret(), dispatch.ttlMinutes());
        } catch (RuntimeException ex) {
            if (dispatch.tokenId() != null) {
                executeVoidInTransaction(() -> emailVerificationTokenRepository.deleteById(dispatch.tokenId()));
            }
            throw ex;
        }
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public AuthResponse.UserInfo confirmEmailVerification(Long userId, AuthRequest.VerifyEmailConfirm request) {
        if (emailVerificationTokenRepository == null) {
            throw AppException.serviceUnavailable("Tính năng xác thực email chưa sẵn sàng");
        }
        User user = findUserById(userId);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw AppException.forbidden("Tài khoản đã bị khóa hoặc vô hiệu hóa.");
        }
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            return userMapper.toUserInfo(user);
        }

        List<EmailVerificationToken> activeTokens =
                emailVerificationTokenRepository.findActiveByUserIdForUpdate(userId);
        if (activeTokens.isEmpty()) {
            throw AppException.badRequest("Không tìm thấy mã OTP xác thực còn hiệu lực");
        }

        EmailVerificationToken token = activeTokens.get(0);
        OffsetDateTime now = OffsetDateTime.now();
        if (!token.getExpiresAt().isAfter(now) || !token.getEmail().equalsIgnoreCase(user.getEmail())) {
            token.setUsedAt(now);
            emailVerificationTokenRepository.save(token);
            throw AppException.badRequest("Mã OTP đã hết hạn hoặc không còn hợp lệ");
        }

        int maxAttempts = authProperties != null ? Math.max(1, authProperties.getEmailVerifyMaxAttempts()) : 5;
        int currentAttempts = token.getAttempts() != null ? token.getAttempts() : 0;
        if (currentAttempts >= maxAttempts) {
            token.setUsedAt(now);
            emailVerificationTokenRepository.save(token);
            throw AppException.badRequest("Mã OTP đã bị khóa do nhập sai quá số lần quy định");
        }

        String candidateHash = hashOtp(userId, user.getEmail(), request.getOtp().trim());
        boolean matches = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                token.getCodeHash().getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            int nextAttempts = currentAttempts + 1;
            token.setAttempts(nextAttempts);
            if (nextAttempts >= maxAttempts) {
                token.setUsedAt(now);
            }
            emailVerificationTokenRepository.save(token);
            throw AppException.badRequest(nextAttempts >= maxAttempts
                    ? "Mã OTP không chính xác và đã bị vô hiệu hóa. Vui lòng gửi lại mã mới."
                    : "Mã OTP không chính xác");
        }

        token.setUsedAt(now);
        emailVerificationTokenRepository.save(token);
        emailVerificationTokenRepository.invalidateAllUnusedByUserId(userId, now);

        user.setEmailVerified(true);
        user = userRepository.save(user);
        log.info("Email verified successfully for userId={}", userId);
        return userMapper.toUserInfo(user);
    }

    @Override
    public AuthResponse.TokenPair loginWithGoogle(AuthRequest.GoogleLogin request) {
        if (googleTokenVerifier == null) {
            throw AppException.serviceUnavailable("Đăng nhập Google chưa được cấu hình");
        }
        GoogleTokenVerifier.GoogleUserClaims claims = googleTokenVerifier.verify(request.getIdToken());
        String normalizedEmail = claims.email().trim().toLowerCase(Locale.ROOT);

        try {
            return upsertAndLoginGoogleUser(claims, normalizedEmail, request.getDeviceInfo());
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent Google login conflict for email={}, retrying idempotent lookup: {}",
                    normalizedEmail, ex.getMessage());
            return upsertAndLoginGoogleUser(claims, normalizedEmail, request.getDeviceInfo());
        }
    }

    private AuthResponse.TokenPair upsertAndLoginGoogleUser(
            GoogleTokenVerifier.GoogleUserClaims claims,
            String normalizedEmail,
            String deviceInfo) {
        GoogleLoginResult result = executeInTransaction(() -> {
            OffsetDateTime now = OffsetDateTime.now();
            Optional<User> foundBySub = userRepository.findByGoogleSub(claims.sub());
            boolean matchedByEmailOnly = false;
            User user;
            if (foundBySub.isPresent()) {
                user = foundBySub.get();
            } else {
                user = userRepository.findByEmail(normalizedEmail).orElse(null);
                matchedByEmailOnly = (user != null);
            }

            String resolvedName = resolveGoogleDisplayName(claims, normalizedEmail);
            if (user != null) {
                if (user.getStatus() == UserStatus.LOCKED) {
                    throw AppException.forbidden("Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.");
                }
                if (user.getStatus() != UserStatus.ACTIVE) {
                    throw AppException.forbidden("Tài khoản đã bị vô hiệu hóa hoặc tạm ngưng.");
                }
                if (user.getGoogleSub() != null && !user.getGoogleSub().equals(claims.sub())) {
                    throw AppException.conflict("Email này đã được liên kết với một tài khoản Google khác");
                }

                if (matchedByEmailOnly) {
                    if (user.getRole() != UserRole.STUDENT) {
                        throw AppException.forbidden("Tài khoản quản trị/CTV không hỗ trợ tự động liên kết Google qua email.");
                    }
                    // P0-A1 defense: neutralize any unverified local registration to prevent OAuth pre-account takeover
                    if (!Boolean.TRUE.equals(user.getEmailVerified())) {
                        user.setPasswordHash(passwordEncoder.encode(generateUrlToken(32)));
                        user.setFullName(resolvedName);
                        user.setPhone(null);
                        refreshTokenRepository.revokeAllByUserId(user.getId());
                        if (passwordResetTokenRepository != null) {
                            passwordResetTokenRepository.invalidateAllUnusedByUserId(user.getId(), now);
                        }
                        if (emailVerificationTokenRepository != null) {
                            emailVerificationTokenRepository.invalidateAllUnusedByUserId(user.getId(), now);
                        }
                    }
                }

                user.setGoogleSub(claims.sub());
                // P0-A2 defense: only verify email if current user.email matches the verified Google claim email
                if (normalizedEmail.equalsIgnoreCase(user.getEmail())) {
                    user.setEmailVerified(true);
                }
                String sanitizedAvatar = sanitizeGoogleAvatarUrl(claims.avatarUrl());
                if (isBlank(user.getAvatarUrl()) && sanitizedAvatar != null) {
                    user.setAvatarUrl(sanitizedAvatar);
                }
                user.setLastLoginAt(now);
                user = userRepository.saveAndFlush(user);
            } else {
                String sanitizedAvatar = sanitizeGoogleAvatarUrl(claims.avatarUrl());
                user = User.builder()
                        .email(normalizedEmail)
                        .passwordHash(passwordEncoder.encode(generateUrlToken(32)))
                        .fullName(resolvedName)
                        .avatarUrl(sanitizedAvatar)
                        .role(UserRole.STUDENT)
                        .status(UserStatus.ACTIVE)
                        .emailVerified(true)
                        .googleSub(claims.sub())
                        .lastLoginAt(now)
                        .build();
                user = userRepository.saveAndFlush(user);
                log.info("New user created via Google Sign-In: id={}", user.getId());
            }

            return new GoogleLoginResult(user.getId(), generateTokenPair(user, deviceInfo));
        });

        // Audit strictly AFTER the user upsert transaction has committed so users.id FK is visible to REQUIRES_NEW
        recordAudit(result.userId(), AuditAction.LOGIN, "USER", result.userId(),
                null, Map.of("method", "GOOGLE"), "Đăng nhập bằng Google thành công");
        return result.tokenPair();
    }

    private String sanitizeGoogleAvatarUrl(String rawUrl) {
        if (isBlank(rawUrl)) {
            return null;
        }
        try {
            return urlValidator().validateAndNormalizeAvatarUrl(truncate(rawUrl, 500));
        } catch (AppException ex) {
            log.warn("Rejected unsafe Google avatarUrl: {}", ex.getMessage());
            return null;
        }
    }

    @Override
    public void deleteMyAccount(Long userId, AuthRequest.DeleteAccount request) {
        boolean hasPassword = request != null && !isBlank(request.getPassword());
        boolean hasGoogleToken = request != null && !isBlank(request.getGoogleIdToken());
        if (!hasPassword && !hasGoogleToken) {
            throw AppException.badRequest("Vui lòng nhập mật khẩu hoặc xác thực Google để xác nhận xóa tài khoản");
        }

        GoogleTokenVerifier.GoogleUserClaims googleClaims = null;
        if (!hasPassword && hasGoogleToken) {
            if (googleTokenVerifier == null) {
                throw AppException.serviceUnavailable("Xác thực Google chưa được cấu hình");
            }
            googleClaims = googleTokenVerifier.verify(request.getGoogleIdToken());
        }

        final GoogleTokenVerifier.GoogleUserClaims verifiedClaims = googleClaims;
        executeVoidInTransaction(() -> {
            User user = findUserById(userId);
            if (user.getStatus() != UserStatus.ACTIVE) {
                throw AppException.forbidden("Tài khoản đã bị khóa hoặc vô hiệu hóa trước đó.");
            }
            if (user.getRole() == UserRole.SUPER_ADMIN) {
                throw AppException.forbidden("Tài khoản quản trị viên cấp cao không thể tự xóa qua API này.");
            }

            if (hasPassword) {
                if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
                    throw AppException.unauthorized("Mật khẩu xác nhận không chính xác");
                }
            } else {
                if (isBlank(user.getGoogleSub()) || verifiedClaims == null
                        || !user.getGoogleSub().equals(verifiedClaims.sub())) {
                    throw AppException.unauthorized("Xác thực Google không khớp với tài khoản hiện tại");
                }
            }

            OffsetDateTime now = OffsetDateTime.now();
            user.setEmail("deleted_" + userId + "_" + generateRandomHex(4) + "@deleted.vsat.local");
            user.setFullName("Người dùng đã xóa");
            user.setPhone(null);
            user.setGender(null);
            user.setDateOfBirth(null);
            user.setAvatarUrl(null);
            user.setGoogleSub(null);
            user.setEmailVerified(false);
            user.setLeaderboardOptIn(false);
            user.setStatus(UserStatus.DEACTIVATED);
            user.setDeletedAt(now);
            user.setPasswordHash(passwordEncoder.encode(generateUrlToken(32)));
            userRepository.saveAndFlush(user);

            refreshTokenRepository.revokeAllByUserId(userId);
            if (passwordResetTokenRepository != null) {
                passwordResetTokenRepository.deleteAllByUserId(userId);
            }
            if (emailVerificationTokenRepository != null) {
                emailVerificationTokenRepository.deleteAllByUserId(userId);
            }
            log.info("User self-deleted and anonymized PII: userId={}", userId);
        });

        // Evict leaderboard cache and record audit strictly AFTER commit
        evictLeaderboardCacheAfterCommit();
        recordAudit(userId, AuditAction.DELETE_ACCOUNT, "USER", userId,
                Map.of("status", UserStatus.ACTIVE.name()),
                Map.of("status", UserStatus.DEACTIVATED.name()),
                "Người dùng tự xóa và ẩn danh hóa tài khoản");
    }

    // ========== Private helpers ==========

    private AuthResponse.TokenPair generateTokenPair(User user, String deviceInfo) {
        String accessToken = jwtUtils.generateAccessToken(user.getId(), user.getEmail(), user.getRole().name());
        String refreshTokenStr = jwtUtils.generateRefreshToken(user.getId());

        // Save hashed refresh token to DB
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(hashRefreshToken(refreshTokenStr))
                .deviceInfo(deviceInfo)
                .expiresAt(OffsetDateTime.now().plusSeconds(jwtUtils.getRefreshTokenExpirationMs() / 1000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshToken);

        return AuthResponse.TokenPair.builder()
                .accessToken(accessToken)
                .refreshToken(refreshTokenStr)
                .user(userMapper.toUserInfo(user))
                .build();
    }

    public static String hashRefreshToken(String rawToken) {
        if (rawToken == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> AppException.notFound("User", userId));
    }

    private <T> T executeInTransaction(Supplier<T> action) {
        if (transactionManager == null) {
            return action.get();
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        return template.execute(status -> action.get());
    }

    private void executeVoidInTransaction(Runnable action) {
        if (transactionManager == null) {
            action.run();
            return;
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.executeWithoutResult(status -> action.run());
    }

    private static String generateUrlToken(int numBytes) {
        byte[] bytes = new byte[numBytes];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String generateRandomHex(int numBytes) {
        byte[] bytes = new byte[numBytes];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String generateNumericOtp() {
        return String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    public static String hashOtp(Long userId, String email, String otp) {
        String normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        return hashRefreshToken(userId + ":" + normalizedEmail + ":" + otp);
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private void scheduleInitialVerificationOtp(User user) {
        OffsetDateTime now = OffsetDateTime.now();
        int ttlMinutes = Math.max(1, authProperties.getEmailVerifyTtlMinutes());
        String otp = generateNumericOtp();
        EmailVerificationToken token = EmailVerificationToken.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .codeHash(hashOtp(user.getId(), user.getEmail(), otp))
                .attempts(0)
                .expiresAt(now.plusMinutes(ttlMinutes))
                .build();
        emailVerificationTokenRepository.save(token);

        final String targetEmail = user.getEmail();
        final String targetName = user.getFullName();
        Runnable sendTask = () -> asyncEmailExecutor.execute(() -> {
            try {
                emailService.sendEmailVerificationOtp(targetEmail, targetName, otp, ttlMinutes);
            } catch (Exception ex) {
                log.warn("Auto-send verification OTP failed after register: {}", ex.getMessage());
            }
        });

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendTask.run();
                }
            });
        } else {
            sendTask.run();
        }
    }

    private static String resolveGoogleDisplayName(
            GoogleTokenVerifier.GoogleUserClaims claims,
            String normalizedEmail) {
        String fallbackName = normalizedEmail.contains("@")
                ? normalizedEmail.substring(0, normalizedEmail.indexOf('@'))
                : "Học viên V-SAT";
        return !isBlank(claims.fullName())
                ? truncate(claims.fullName().trim(), 150)
                : truncate(fallbackName, 150);
    }

    private void recordAudit(
            Long actorUserId,
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    ) {
        if (auditLogService != null) {
            auditLogService.record(actorUserId, action, entityType, entityId, oldValue, newValue, description);
        }
    }

    private void recordAuditAfterCommit(
            Long actorUserId,
            AuditAction action,
            String entityType,
            Long entityId,
            Map<String, Object> oldValue,
            Map<String, Object> newValue,
            String description
    ) {
        if (auditLogService == null) {
            return;
        }
        Runnable auditTask = () -> auditLogService.record(
                actorUserId, action, entityType, entityId, oldValue, newValue, description);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    auditTask.run();
                }
            });
        } else {
            auditTask.run();
        }
    }

    private void evictLeaderboardCacheAfterCommit() {
        if (cacheManager == null) {
            return;
        }
        Runnable evictTask = () -> {
            Cache leaderboardCache = cacheManager.getCache("leaderboard");
            if (leaderboardCache != null) {
                leaderboardCache.clear();
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictTask.run();
                }
            });
        } else {
            evictTask.run();
        }
    }

    private record GoogleLoginResult(Long userId, AuthResponse.TokenPair tokenPair) {}

    private record PendingEmailDispatch(Long tokenId, String email, String fullName, String secret, int ttlMinutes) {}
}
