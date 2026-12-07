package com.vsatcompass.api.service;

import com.vsatcompass.api.repository.EmailVerificationTokenRepository;
import com.vsatcompass.api.repository.PasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthTokenCleanupService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Scheduled(cron = "0 15 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime usedCutoff = now.minusDays(7);
        int resetsDeleted = passwordResetTokenRepository.deleteExpiredOrOldUsed(now, usedCutoff);
        int verifyDeleted = emailVerificationTokenRepository.deleteExpiredOrOldUsed(now, usedCutoff);
        if (resetsDeleted > 0 || verifyDeleted > 0) {
            log.info("Cleaned up auth lifecycle tokens: passwordReset={}, emailVerify={}",
                    resetsDeleted, verifyDeleted);
        }
    }
}
