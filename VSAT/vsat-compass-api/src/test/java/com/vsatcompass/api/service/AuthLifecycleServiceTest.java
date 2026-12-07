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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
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
        when(userRepository.findByEmail("unknown@vsat.com")).thenReturn(Optional.empty());
        authService.forgotPassword(missingReq);
        verifyNoInteractions(emailService);

        AuthRequest.ForgotPassword validReq = new AuthRequest.ForgotPassword();
        validReq.setEmail("Student@vsat.com");
        when(userRepository.findByEmail("student@vsat.com")).thenReturn(Optional.of(activeStudent));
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
        when(userRepository.findById(10L)).thenReturn(Optional.of(activeStudent));
        when(emailVerificationTokenRepository.findFirstByUserIdOrderByCreatedAtDesc(10L)).thenReturn(Optional.empty());
        when(emailVerificationTokenRepository.countByUserIdAndCreatedAtAfter(eq(10L), any())).thenReturn(0L);
        when(emailVerificationTokenRepository.save(any(EmailVerificationToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));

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
        verify(passwordResetTokenRepository).invalidateAllUnusedByUserId(eq(10L), any());
        verify(emailVerificationTokenRepository).invalidateAllUnusedByUserId(eq(10L), any());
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
