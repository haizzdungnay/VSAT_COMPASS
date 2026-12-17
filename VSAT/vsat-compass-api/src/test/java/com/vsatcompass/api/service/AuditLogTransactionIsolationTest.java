package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AuthRequest;
import com.vsatcompass.api.dto.response.AuthResponse;
import com.vsatcompass.api.entity.AuditLog;
import com.vsatcompass.api.entity.RefreshToken;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.mapper.UserMapper;
import com.vsatcompass.api.repository.AuditLogRepository;
import com.vsatcompass.api.repository.RefreshTokenRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.service.impl.AuditLogServiceImpl;
import com.vsatcompass.api.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

/**
 * Real Spring AOP + PlatformTransactionManager verification for P0-1:
 * 1. AuditLogServiceImpl uses programmatic TransactionTemplate(REQUIRES_NEW) inside try/catch,
 *    so any persistence/rollback failure in audit logging NEVER poisons or triggers
 *    UnexpectedRollbackException in an outer @Transactional business method.
 * 2. AuthServiceImpl.loginWithGoogle commits the new-user upsert transaction BEFORE
 *    AuditLogService.record executes its REQUIRES_NEW transaction (preventing FK violation on users.id).
 */
@SpringJUnitConfig(AuditLogTransactionIsolationTest.TestConfig.class)
@TestPropertySource(properties = {
        "app.jwt.secret=dGVzdC1zZWNyZXQta2V5LTMyLWJ5dGVzLW1pbmltdW0=",
        "app.jwt.access-token-expiration-ms=900000",
        "app.jwt.refresh-token-expiration-ms=2592000000"
})
@DisplayName("P0-1: AuditLog Spring AOP Transaction Isolation & Google First-Login Commit Ordering")
class AuditLogTransactionIsolationTest {

    @Autowired
    private RecordingTransactionManager transactionManager;

    @Autowired
    private OuterBusinessService outerBusinessService;

    @Autowired
    private AuthService authService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private GoogleTokenVerifier googleTokenVerifier;

    @BeforeEach
    void setUp() {
        transactionManager.reset();
        reset(auditLogRepository, userRepository, refreshTokenRepository,
                passwordEncoder, jwtUtils, userMapper, googleTokenVerifier);
    }

    @Test
    @DisplayName("Outer @Transactional business flow commits cleanly even when AuditLog REQUIRES_NEW fails and rolls back")
    void outerTransactionalBusinessFlow_commitsCleanlyWhenAuditFails() {
        when(auditLogRepository.saveAndFlush(any(AuditLog.class)))
                .thenThrow(new DataIntegrityViolationException("Simulated audit_logs FK constraint failure"));

        String result = outerBusinessService.performBusinessMutationWithAudit(42L);

        assertThat(result).isEqualTo("COMMITTED_OK");
        // Verify exact Spring transaction lifecycle:
        // tx-1 (outer business) starts -> tx-2 (REQUIRES_NEW audit) starts & rolls back -> tx-1 commits cleanly!
        assertThat(transactionManager.events()).containsExactly(
                "BEGIN:tx-1",
                "BUSINESS_MUTATION:42",
                "BEGIN:tx-2",
                "ROLLBACK:tx-2",
                "COMMIT:tx-1"
        );
    }

    @Test
    @DisplayName("First-time loginWithGoogle commits new user transaction BEFORE AuditLog REQUIRES_NEW runs")
    void firstTimeGoogleLogin_commitsUserBeforeAuditRuns() {
        when(googleTokenVerifier.verify("valid-id-token")).thenReturn(
                new GoogleTokenVerifier.GoogleUserClaims(
                        "google-sub-new-user",
                        "new.student@example.com",
                        "New Student",
                        "https://lh3.googleusercontent.com/avatar.png",
                        true
                )
        );
        when(userRepository.findByGoogleSub("google-sub-new-user")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("new.student@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$encodedRandomSecret");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(777L);
            transactionManager.recordEvent("USER_SAVED:" + u.getId());
            return u;
        });
        when(jwtUtils.generateAccessToken(777L, "new.student@example.com", "STUDENT")).thenReturn("access-jwt");
        when(jwtUtils.generateRefreshToken(777L)).thenReturn("refresh-jwt");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(2_592_000_000L);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toUserInfo(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return AuthResponse.UserInfo.builder()
                    .id(u.getId())
                    .email(u.getEmail())
                    .fullName(u.getFullName())
                    .build();
        });
        when(auditLogRepository.saveAndFlush(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog entry = inv.getArgument(0);
            transactionManager.recordEvent("AUDIT_SAVED:actor=" + entry.getActorUserId());
            return entry;
        });

        AuthRequest.GoogleLogin request = new AuthRequest.GoogleLogin();
        request.setIdToken("valid-id-token");
        request.setDeviceInfo("Android-Test");

        AuthResponse.TokenPair tokens = authService.loginWithGoogle(request);

        assertThat(tokens.getAccessToken()).isEqualTo("access-jwt");
        assertThat(tokens.getUser().getId()).isEqualTo(777L);

        // Critical invariant: COMMIT:tx-1 MUST happen strictly BEFORE BEGIN:tx-2 / AUDIT_SAVED
        List<String> events = transactionManager.events();
        assertThat(events).containsExactly(
                "BEGIN:tx-1",
                "USER_SAVED:777",
                "COMMIT:tx-1",
                "BEGIN:tx-2",
                "AUDIT_SAVED:actor=777",
                "COMMIT:tx-2"
        );
    }

    @Test
    @DisplayName("First-time loginWithGoogle still succeeds if post-commit AuditLog write fails")
    void firstTimeGoogleLogin_auditFailureDoesNotBreakLogin() {
        when(googleTokenVerifier.verify("valid-id-token-2")).thenReturn(
                new GoogleTokenVerifier.GoogleUserClaims(
                        "google-sub-audit-fail",
                        "audit.fail@example.com",
                        "Audit Fail Student",
                        null,
                        true
                )
        );
        when(userRepository.findByGoogleSub("google-sub-audit-fail")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("audit.fail@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$encodedRandomSecret");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(888L);
            transactionManager.recordEvent("USER_SAVED:" + u.getId());
            return u;
        });
        when(jwtUtils.generateAccessToken(888L, "audit.fail@example.com", "STUDENT")).thenReturn("access-jwt-2");
        when(jwtUtils.generateRefreshToken(888L)).thenReturn("refresh-jwt-2");
        when(jwtUtils.getRefreshTokenExpirationMs()).thenReturn(2_592_000_000L);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userMapper.toUserInfo(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return AuthResponse.UserInfo.builder().id(u.getId()).email(u.getEmail()).build();
        });
        when(auditLogRepository.saveAndFlush(any(AuditLog.class)))
                .thenThrow(new DataIntegrityViolationException("Simulated audit insert error"));

        AuthRequest.GoogleLogin request = new AuthRequest.GoogleLogin();
        request.setIdToken("valid-id-token-2");

        AuthResponse.TokenPair tokens = authService.loginWithGoogle(request);
        assertThat(tokens.getAccessToken()).isEqualTo("access-jwt-2");
        assertThat(transactionManager.events()).containsExactly(
                "BEGIN:tx-1",
                "USER_SAVED:888",
                "COMMIT:tx-1",
                "BEGIN:tx-2",
                "ROLLBACK:tx-2"
        );
    }

    @Configuration
    @EnableTransactionManagement
    static class TestConfig {

        @Bean
        RecordingTransactionManager transactionManager() {
            return new RecordingTransactionManager();
        }

        @Bean
        AuditLogRepository auditLogRepository() {
            return mock(AuditLogRepository.class);
        }

        @Bean
        UserRepository userRepository() {
            return mock(UserRepository.class);
        }

        @Bean
        RefreshTokenRepository refreshTokenRepository() {
            return mock(RefreshTokenRepository.class);
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return mock(PasswordEncoder.class);
        }

        @Bean
        JwtUtils jwtUtils() {
            return mock(JwtUtils.class);
        }

        @Bean
        UserMapper userMapper() {
            return mock(UserMapper.class);
        }

        @Bean
        GoogleTokenVerifier googleTokenVerifier() {
            return mock(GoogleTokenVerifier.class);
        }

        @Bean
        AuditLogService auditLogService(AuditLogRepository auditLogRepository, UserRepository userRepository) {
            return new AuditLogServiceImpl(auditLogRepository, userRepository);
        }

        @Bean
        AuthService authService(
                UserRepository userRepository,
                RefreshTokenRepository refreshTokenRepository,
                PasswordEncoder passwordEncoder,
                JwtUtils jwtUtils,
                UserMapper userMapper
        ) {
            return new AuthServiceImpl(userRepository, refreshTokenRepository, passwordEncoder, jwtUtils, userMapper);
        }

        @Bean
        OuterBusinessService outerBusinessService(
                AuditLogService auditLogService,
                RecordingTransactionManager transactionManager
        ) {
            return new OuterBusinessService(auditLogService, transactionManager);
        }
    }

    static class OuterBusinessService {
        private final AuditLogService auditLogService;
        private final RecordingTransactionManager txManager;

        OuterBusinessService(AuditLogService auditLogService, RecordingTransactionManager txManager) {
            this.auditLogService = auditLogService;
            this.txManager = txManager;
        }

        @Transactional
        public String performBusinessMutationWithAudit(Long entityId) {
            txManager.recordEvent("BUSINESS_MUTATION:" + entityId);
            auditLogService.record(
                    entityId,
                    AuditAction.UPDATE,
                    "EXAM",
                    entityId,
                    null,
                    Map.of("status", "PUBLISHED"),
                    "Triggering failing audit inside outer business tx"
            );
            return "COMMITTED_OK";
        }
    }

    /**
     * Lightweight PlatformTransactionManager that supports suspending outer transactions
     * for PROPAGATION_REQUIRES_NEW and records exact BEGIN/COMMIT/ROLLBACK ordering.
     */
    static class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private final AtomicInteger counter = new AtomicInteger(0);
        private final ThreadLocal<String> activeTx = new ThreadLocal<>();
        private final List<String> events = Collections.synchronizedList(new ArrayList<>());

        void reset() {
            counter.set(0);
            activeTx.remove();
            events.clear();
        }

        void recordEvent(String event) {
            events.add(event);
        }

        List<String> events() {
            return List.copyOf(events);
        }

        @Override
        protected Object doGetTransaction() throws TransactionException {
            return new TxHandle(activeTx.get());
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) throws TransactionException {
            return ((TxHandle) transaction).txId != null;
        }

        @Override
        protected Object doSuspend(Object transaction) throws TransactionException {
            String suspended = activeTx.get();
            activeTx.remove();
            return suspended;
        }

        @Override
        protected void doResume(Object transaction, Object suspendedResources) throws TransactionException {
            if (suspendedResources instanceof String txId) {
                activeTx.set(txId);
            }
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) throws TransactionException {
            String txId = "tx-" + counter.incrementAndGet();
            ((TxHandle) transaction).txId = txId;
            activeTx.set(txId);
            events.add("BEGIN:" + txId);
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) throws TransactionException {
            String txId = ((TxHandle) status.getTransaction()).txId;
            events.add("COMMIT:" + txId);
            activeTx.remove();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) throws TransactionException {
            String txId = ((TxHandle) status.getTransaction()).txId;
            events.add("ROLLBACK:" + txId);
            activeTx.remove();
        }

        private static final class TxHandle {
            private String txId;

            TxHandle(String txId) {
                this.txId = txId;
            }
        }
    }
}
