package com.vsatcompass.api.service;

import com.vsatcompass.api.config.AuthProperties;
import com.vsatcompass.api.dto.request.AuthRequest;
import com.vsatcompass.api.dto.response.AuthResponse;
import com.vsatcompass.api.entity.EmailVerificationToken;
import com.vsatcompass.api.entity.PasswordResetToken;
import com.vsatcompass.api.entity.RefreshToken;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.mapper.UserMapper;
import com.vsatcompass.api.repository.EmailVerificationTokenRepository;
import com.vsatcompass.api.repository.PasswordResetTokenRepository;
import com.vsatcompass.api.repository.RefreshTokenRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthLifecycleService - AUTH-1 reset, OTP verify, Google OAuth, delete account")
class AuthLifecycleServiceTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtUtils jwtUtils;
    @Mock UserMapper userMapper;

    @Mock PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock EmailService emailService;
    @Mock GoogleTokenVerifier googleTokenVerifier;
    @Mock CacheManager cacheManager;

    @InjectMocks AuthServiceImpl authService;

    private AuthProperties authProperties;
    private User activeStudent;

    @BeforeEach
    void setUp() {
        authProperties = new AuthProperties();
        authProperties.setTokenCooldownSeconds(60);
        authProperties.setTokenMaxPerHour(5);
        authProperties.setPasswordResetTtlMinutes(15);
        authProperties.setEmailVerifyTtlMinutes(15);
        authProperties.setEmailVerifyMaxAttempts(5);

        ReflectionTestUtils.setField(authService, "passwordResetTokenRepository", passwordResetTokenRepository);
        ReflectionTestUtils.setField(authService, "emailVerificationTokenRepository", emailVerificationTokenRepository);
        ReflectionTestUtils.setField(authService, "emailService", emailService);
        ReflectionTestUtils.setField(authService, "googleTokenVerifier", googleTokenVerifier);
        ReflectionTestUtils.setField(authService, "authProperties", authProperties);
        ReflectionTestUtils.setField(authService, "cacheManager", cacheManager);
        ReflectionTestUtils.setField(authService, "asyncEmailExecutor", (Executor) Runnable::run);

        activeStudent = User.builder()
                .id(10L)
                .email("student@vsat.com")
                .passwordHash("$2a$10$encoded")
                .fullName("Học Viên A")
                .phone("0901234567")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .leaderboardOptIn(true)
                .build();

        lenient().when(userMapper.toUserInfo(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return AuthResponse.UserInfo.builder()
                    .id(u.getId())
                    .email(u.getEmail())
                    .fullName(u.getFullName())
                    .emailVerified(u.getEmailVerified())
                    .hasGoogleLinked(u.getGoogleSub() != null)
                    .build();
        });
    }

    @Test
    @DisplayName("forgotPassword creates SHA-256 token and emails active user, silent on unknown or locked user")
    void forgotPassword_antiEnumerationAndCooldown() {
        AuthRequest.ForgotPassword missingReq = new AuthRequest.ForgotPassword();
        missingReq.setEmail("unknown@vsat.com");
        when(userRepository.findByEmailForUpdate("unknown@vsat.com")).thenReturn(Optional.empty());
        authService.forgotPassword(missingReq);
        verifyNoInteractions(emailService);

        AuthRequest.ForgotPassword validReq = new AuthRequest.ForgotPassword();
        validReq.setEmail("Student@vsat.com");
        when(userRepository.findByEmailForUpdate("student@vsat.com")).thenReturn(Optional.of(activeStudent));
        when(passwordResetTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.empty());
        when(passwordResetTokenRepository.countByUserIdAndCreatedAtAfter(eq(10L), any())).thenReturn(0L);
        when(passwordResetTokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.forgotPassword(validReq);

        ArgumentCaptor<PasswordResetToken> tokenCap = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(tokenCap.capture());
        ArgumentCaptor<String> rawCap = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordReset(eq("student@vsat.com"), eq("Học Viên A"), rawCap.capture(), eq(15));
        assertThat(tokenCap.getValue().getTokenHash())
                .isEqualTo(AuthServiceImpl.hashRefreshToken(rawCap.getValue()));

        // Within 60s cooldown -> silently suppressed
        when(passwordResetTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(10L))
                .thenReturn(Optional.of(PasswordResetToken.builder()
                        .userId(10L)
                        .createdAt(OffsetDateTime.now().minusSeconds(10))
                        .build()));
        authService.forgotPassword(validReq);
        verify(emailService).sendPasswordReset(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("resetPassword updates password hash, marks token used, revokes all refresh tokens, rejects reuse")
    void resetPassword_happyPathAndExpiredRejected() {
        String raw = "raw-reset-token-123";
        String hash = AuthServiceImpl.hashRefreshToken(raw);
        PasswordResetToken stored = PasswordResetToken.builder()
                .id(1L)
                .userId(10L)
                .tokenHash(hash)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();

        when(passwordResetTokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(stored));
        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(passwordEncoder.encode("NewPass123")).thenReturn("$2a$10$newHash");

        AuthRequest.ResetPassword req = new AuthRequest.ResetPassword();
        req.setToken(raw);
        req.setNewPassword("NewPass123");

        authService.resetPassword(req);

        assertThat(stored.getUsedAt()).isNotNull();
        assertThat(activeStudent.getPasswordHash()).isEqualTo("$2a$10$newHash");
        verify(refreshTokenRepository).revokeAllByUserId(10L);

        assertThatThrownBy(() -> authService.resetPassword(req))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("sendEmailVerification dispatches 6-digit OTP and confirmEmailVerification locks out after 5 bad tries")
    void emailVerification_otpAndLockout() {
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(activeStudent));
        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(emailVerificationTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.empty());
        when(emailVerificationTokenRepository.countByUserIdAndCreatedAtAfter(eq(10L), any())).thenReturn(0L);
        when(emailVerificationTokenRepository.save(any(EmailVerificationToken.class)))
                .thenAnswer(inv -> {
                    EmailVerificationToken t = inv.getArgument(0);
                    t.setId(5L);
                    return t;
                });

        authService.sendEmailVerification(10L);

        ArgumentCaptor<String> otpCap = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmailVerificationOtp(eq("student@vsat.com"), eq("Học Viên A"), otpCap.capture(), eq(15));
        String issuedOtp = otpCap.getValue();
        assertThat(issuedOtp).matches("^[0-9]{6}$");

        EmailVerificationToken stored = EmailVerificationToken.builder()
                .id(5L)
                .userId(10L)
                .email("student@vsat.com")
                .codeHash(AuthServiceImpl.hashOtp(10L, "student@vsat.com", issuedOtp))
                .attempts(0)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        when(emailVerificationTokenRepository.findActiveByUserIdForUpdate(10L)).thenReturn(List.of(stored));

        AuthRequest.VerifyEmailConfirm wrongReq = new AuthRequest.VerifyEmailConfirm();
        wrongReq.setOtp("000000".equals(issuedOtp) ? "111111" : "000000");

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.confirmEmailVerification(10L, wrongReq))
                    .isInstanceOfSatisfying(AppException.class,
                            ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThat(stored.getAttempts()).isEqualTo(5);
        assertThat(stored.getUsedAt()).isNotNull();

        // New valid token succeeds
        EmailVerificationToken fresh = EmailVerificationToken.builder()
                .id(6L)
                .userId(10L)
                .email("student@vsat.com")
                .codeHash(AuthServiceImpl.hashOtp(10L, "student@vsat.com", "654321"))
                .attempts(0)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        when(emailVerificationTokenRepository.findActiveByUserIdForUpdate(10L)).thenReturn(List.of(fresh));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthRequest.VerifyEmailConfirm okReq = new AuthRequest.VerifyEmailConfirm();
        okReq.setOtp("654321");
        AuthResponse.UserInfo verified = authService.confirmEmailVerification(10L, okReq);

        assertThat(verified.getEmailVerified()).isTrue();
        assertThat(fresh.getUsedAt()).isNotNull();
    }

    @Test
    @DisplayName("confirmEmailVerification rejects OTP if user changed email via PUT /auth/me")
    void confirmEmailVerification_rejectsEmailMismatch() {
        EmailVerificationToken oldEmailToken = EmailVerificationToken.builder()
                .id(7L)
                .userId(10L)
                .email("old@vsat.com")
                .codeHash(AuthServiceImpl.hashOtp(10L, "old@vsat.com", "123456"))
                .attempts(0)
                .expiresAt(OffsetDateTime.now().plusMinutes(10))
                .build();
        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(emailVerificationTokenRepository.findActiveByUserIdForUpdate(10L)).thenReturn(List.of(oldEmailToken));
        when(emailVerificationTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthRequest.VerifyEmailConfirm req = new AuthRequest.VerifyEmailConfirm();
        req.setOtp("123456");

        assertThatThrownBy(() -> authService.confirmEmailVerification(10L, req))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(oldEmailToken.getUsedAt()).isNotNull();
        assertThat(activeStudent.getEmailVerified()).isFalse();
    }

    @Test
    @DisplayName("loginWithGoogle creates new verified STUDENT or links existing user and enforces LOCKED/conflict")
    void loginWithGoogle_createLinkAndRejectsLocked() {
        var newClaims = new GoogleTokenVerifier.GoogleUserClaims(
                "google-sub-new", "newgoogle@gmail.com", "New Google User", "https://pic", true);
        when(googleTokenVerifier.verify("tok-new")).thenReturn(newClaims);
        when(userRepository.findByGoogleSub("google-sub-new")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("newgoogle@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$rand");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(jwtUtils.generateAccessToken(eq(99L), eq("newgoogle@gmail.com"), eq("STUDENT"))).thenReturn("G_ACC");
        when(jwtUtils.generateRefreshToken(99L)).thenReturn("G_REF");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(604_800_000L);

        AuthRequest.GoogleLogin reqNew = new AuthRequest.GoogleLogin();
        reqNew.setIdToken("tok-new");
        AuthResponse.TokenPair created = authService.loginWithGoogle(reqNew);
        assertThat(created.getAccessToken()).isEqualTo("G_ACC");
        assertThat(created.getUser().getEmailVerified()).isTrue();
        assertThat(created.getUser().getHasGoogleLinked()).isTrue();

        // Conflict when email already linked to a different googleSub
        activeStudent.setGoogleSub("other-sub");
        var conflictClaims = new GoogleTokenVerifier.GoogleUserClaims(
                "google-sub-hijack", "student@vsat.com", "Attacker", null, true);
        when(googleTokenVerifier.verify("tok-conflict")).thenReturn(conflictClaims);
        when(userRepository.findByGoogleSub("google-sub-hijack")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("student@vsat.com")).thenReturn(Optional.of(activeStudent));

        AuthRequest.GoogleLogin reqConflict = new AuthRequest.GoogleLogin();
        reqConflict.setIdToken("tok-conflict");
        assertThatThrownBy(() -> authService.loginWithGoogle(reqConflict))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("deleteMyAccount requires re-auth, blocks SUPER_ADMIN, anonymizes PII, revokes all tokens")
    void deleteMyAccount_reauthAndAnonymize() {
        AuthRequest.DeleteAccount missingAuth = new AuthRequest.DeleteAccount();
        assertThatThrownBy(() -> authService.deleteMyAccount(10L, missingAuth))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        User superAdmin = User.builder().id(1L).role(UserRole.SUPER_ADMIN).status(UserStatus.ACTIVE).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(superAdmin));
        AuthRequest.DeleteAccount adminReq = new AuthRequest.DeleteAccount();
        adminReq.setPassword("Pass1234!");
        assertThatThrownBy(() -> authService.deleteMyAccount(1L, adminReq))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(passwordEncoder.matches("Wrong1234", "$2a$10$encoded")).thenReturn(false);
        AuthRequest.DeleteAccount wrongPassReq = new AuthRequest.DeleteAccount();
        wrongPassReq.setPassword("Wrong1234");
        assertThatThrownBy(() -> authService.deleteMyAccount(10L, wrongPassReq))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        when(passwordEncoder.matches("Right1234", "$2a$10$encoded")).thenReturn(true);
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$wiped");
        AuthRequest.DeleteAccount okReq = new AuthRequest.DeleteAccount();
        okReq.setPassword("Right1234");
        authService.deleteMyAccount(10L, okReq);

        assertThat(activeStudent.getStatus()).isEqualTo(UserStatus.DEACTIVATED);
        assertThat(activeStudent.getDeletedAt()).isNotNull();
        assertThat(activeStudent.getEmail()).startsWith("deleted_10_").endsWith("@deleted.vsat.local");
        assertThat(activeStudent.getFullName()).isEqualTo("Người dùng đã xóa");
        assertThat(activeStudent.getPhone()).isNull();
        assertThat(activeStudent.getLeaderboardOptIn()).isFalse();
        verify(refreshTokenRepository).revokeAllByUserId(10L);
        verify(passwordResetTokenRepository).deleteAllByUserId(10L);
        verify(emailVerificationTokenRepository).deleteAllByUserId(10L);
    }

    @Test
    @DisplayName("P0-A1: Google login matching unverified local STUDENT overwrites attacker password, phone, and revokes old tokens; blocks admin auto-link")
    void loginWithGoogle_preventsOAuthPreAccountTakeoverAndAdminLink() {
        User preRegistered = User.builder()
                .id(44L)
                .email("victim@gmail.com")
                .passwordHash("$2a$10$attackerHash")
                .fullName("Attacker Name")
                .phone("0999888777")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .build();
        var victimClaims = new GoogleTokenVerifier.GoogleUserClaims(
                "google-sub-victim", "victim@gmail.com", "Real Victim", "https://pic", true);
        when(googleTokenVerifier.verify("tok-victim")).thenReturn(victimClaims);
        when(userRepository.findByGoogleSub("google-sub-victim")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("victim@gmail.com")).thenReturn(Optional.of(preRegistered));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$freshWipedHash");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtils.generateAccessToken(eq(44L), eq("victim@gmail.com"), eq("STUDENT"))).thenReturn("V_ACC");
        when(jwtUtils.generateRefreshToken(44L)).thenReturn("V_REF");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(604_800_000L);

        AuthRequest.GoogleLogin req = new AuthRequest.GoogleLogin();
        req.setIdToken("tok-victim");
        AuthResponse.TokenPair pair = authService.loginWithGoogle(req);

        assertThat(pair.getAccessToken()).isEqualTo("V_ACC");
        assertThat(preRegistered.getPasswordHash()).isEqualTo("$2a$10$freshWipedHash");
        assertThat(preRegistered.getFullName()).isEqualTo("Real Victim");
        assertThat(preRegistered.getPhone()).isNull();
        assertThat(preRegistered.getGoogleSub()).isEqualTo("google-sub-victim");
        assertThat(preRegistered.getEmailVerified()).isTrue();
        verify(refreshTokenRepository).revokeAllByUserId(44L);
        verify(passwordResetTokenRepository).invalidateAllUnusedByUserId(eq(44L), any());
        verify(emailVerificationTokenRepository).invalidateAllUnusedByUserId(eq(44L), any());

        // Non-STUDENT cannot be auto-linked via email
        User admin = User.builder()
                .id(1L).email("admin@gmail.com").role(UserRole.SUPER_ADMIN).status(UserStatus.ACTIVE).emailVerified(true).build();
        var adminClaims = new GoogleTokenVerifier.GoogleUserClaims("sub-admin", "admin@gmail.com", "Admin", null, true);
        when(googleTokenVerifier.verify("tok-admin")).thenReturn(adminClaims);
        when(userRepository.findByGoogleSub("sub-admin")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("admin@gmail.com")).thenReturn(Optional.of(admin));

        AuthRequest.GoogleLogin adminReq = new AuthRequest.GoogleLogin();
        adminReq.setIdToken("tok-admin");
        assertThatThrownBy(() -> authService.loginWithGoogle(adminReq))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    @DisplayName("P0-A2 & P0-3: updateProfile requires valid currentPassword on email change, clears googleSub, and loginWithGoogle only verifies matching email")
    void updateProfileAndGoogleLogin_preventEmailVerifyBypass() {
        User googleUser = User.builder()
                .id(55L)
                .email("attacker@gmail.com")
                .passwordHash("$2a$10$storedHash")
                .googleSub("sub-attacker")
                .emailVerified(true)
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        when(userRepository.findById(55L)).thenReturn(Optional.of(googleUser));
        when(passwordEncoder.matches("ValidPass1!", "$2a$10$storedHash")).thenReturn(true);
        when(userRepository.existsByEmail("victim@school.edu.vn")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // Missing currentPassword on email change must be rejected with 400
        AuthRequest.UpdateProfile noPassReq = new AuthRequest.UpdateProfile();
        noPassReq.setEmail("victim@school.edu.vn");
        assertThatThrownBy(() -> authService.updateProfile(55L, noPassReq))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        // Wrong currentPassword on email change must be rejected with 403
        when(passwordEncoder.matches("WrongPass!", "$2a$10$storedHash")).thenReturn(false);
        AuthRequest.UpdateProfile badPassReq = new AuthRequest.UpdateProfile();
        badPassReq.setEmail("victim@school.edu.vn");
        badPassReq.setCurrentPassword("WrongPass!");
        assertThatThrownBy(() -> authService.updateProfile(55L, badPassReq))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        // Valid currentPassword succeeds, clears googleSub + emailVerified, and revokes reset & verify tokens
        Cache lbCache = mock(Cache.class);
        when(cacheManager.getCache("leaderboard")).thenReturn(lbCache);
        AuthRequest.UpdateProfile updateReq = new AuthRequest.UpdateProfile();
        updateReq.setEmail("victim@school.edu.vn");
        updateReq.setFullName("New Display Name");
        updateReq.setCurrentPassword("ValidPass1!");
        AuthResponse.UserInfo updated = authService.updateProfile(55L, updateReq);

        assertThat(updated.getEmailVerified()).isFalse();
        assertThat(updated.getHasGoogleLinked()).isFalse();
        assertThat(googleUser.getGoogleSub()).isNull();
        verify(emailVerificationTokenRepository).invalidateAllUnusedByUserId(eq(55L), any());
        verify(passwordResetTokenRepository).invalidateAllUnusedByUserId(eq(55L), any());
        verify(lbCache).clear();

        // Even if googleSub matches a record with a different email, emailVerified stays false
        User mismatched = User.builder()
                .id(56L)
                .email("unowned@school.edu.vn")
                .googleSub("sub-attacker-2")
                .emailVerified(false)
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        var claims = new GoogleTokenVerifier.GoogleUserClaims(
                "sub-attacker-2", "attacker@gmail.com", "Attacker", null, true);
        when(googleTokenVerifier.verify("tok-mismatch")).thenReturn(claims);
        when(userRepository.findByGoogleSub("sub-attacker-2")).thenReturn(Optional.of(mismatched));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtils.generateAccessToken(eq(56L), anyString(), eq("STUDENT"))).thenReturn("ACC56");
        when(jwtUtils.generateRefreshToken(56L)).thenReturn("REF56");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(604_800_000L);

        AuthRequest.GoogleLogin mismatchLogin = new AuthRequest.GoogleLogin();
        mismatchLogin.setIdToken("tok-mismatch");
        AuthResponse.TokenPair pair = authService.loginWithGoogle(mismatchLogin);
        assertThat(pair.getUser().getEmailVerified()).isFalse();
    }

    @Test
    @DisplayName("P1-A3, P1-A4, P2-1: concurrent Google race retries cleanly, deleteMyAccount clears leaderboard cache, failed OTP email deletes token")
    void googleConcurrentRetry_cacheEvict_andOtpFailureCompensation() {
        // P1-A3: DataIntegrityViolationException triggers idempotent retry lookup
        var claims = new GoogleTokenVerifier.GoogleUserClaims("sub-race", "race@gmail.com", "Race", null, true);
        User raceWinner = User.builder()
                .id(77L).email("race@gmail.com").googleSub("sub-race").emailVerified(true)
                .role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        when(googleTokenVerifier.verify("tok-race")).thenReturn(claims);
        when(userRepository.findByGoogleSub("sub-race"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(raceWinner));
        when(userRepository.findByEmail("race@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$rand");
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"))
                .thenReturn(raceWinner);
        when(jwtUtils.generateAccessToken(eq(77L), eq("race@gmail.com"), eq("STUDENT"))).thenReturn("RACE_ACC");
        when(jwtUtils.generateRefreshToken(77L)).thenReturn("RACE_REF");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(604_800_000L);

        AuthRequest.GoogleLogin raceReq = new AuthRequest.GoogleLogin();
        raceReq.setIdToken("tok-race");
        AuthResponse.TokenPair racePair = authService.loginWithGoogle(raceReq);
        assertThat(racePair.getAccessToken()).isEqualTo("RACE_ACC");

        // P1-A4: cacheManager evicts leaderboard on deleteMyAccount
        Cache lbCache = mock(Cache.class);
        when(cacheManager.getCache("leaderboard")).thenReturn(lbCache);
        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(passwordEncoder.matches("Pass!", activeStudent.getPasswordHash())).thenReturn(true);
        AuthRequest.DeleteAccount delReq = new AuthRequest.DeleteAccount();
        delReq.setPassword("Pass!");
        authService.deleteMyAccount(10L, delReq);
        verify(lbCache).clear();

        // P2-1: failed OTP email deletes saved token so cooldown isn't burned
        activeStudent.setStatus(UserStatus.ACTIVE);
        activeStudent.setEmailVerified(false);
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(activeStudent));
        when(emailVerificationTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.empty());
        when(emailVerificationTokenRepository.countByUserIdAndCreatedAtAfter(eq(10L), any())).thenReturn(0L);
        when(emailVerificationTokenRepository.save(any())).thenAnswer(inv -> {
            EmailVerificationToken t = inv.getArgument(0);
            t.setId(888L);
            return t;
        });
        doThrow(AppException.serviceUnavailable("Resend down"))
                .when(emailService).sendEmailVerificationOtp(anyString(), anyString(), anyString(), anyInt());

        assertThatThrownBy(() -> authService.sendEmailVerification(10L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verify(emailVerificationTokenRepository).deleteById(888L);
    }

    @Test
    @DisplayName("External HTTP/SMTP auth methods do NOT hold DB transactions via @Transactional")
    void externalAuthMethods_haveNoOuterTransactional() throws NoSuchMethodException {
        assertThat(AuthServiceImpl.class.getMethod("forgotPassword", AuthRequest.ForgotPassword.class)
                .isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(AuthServiceImpl.class.getMethod("sendEmailVerification", Long.class)
                .isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(AuthServiceImpl.class.getMethod("loginWithGoogle", AuthRequest.GoogleLogin.class)
                .isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(AuthServiceImpl.class.getMethod("deleteMyAccount", Long.class, AuthRequest.DeleteAccount.class)
                .isAnnotationPresent(Transactional.class)).isFalse();
    }
}
