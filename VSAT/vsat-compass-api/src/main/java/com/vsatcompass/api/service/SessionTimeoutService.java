package com.vsatcompass.api.service;

import com.vsatcompass.api.repository.ExamSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionTimeoutService {

    private static final int BATCH_SIZE = 200;
    private static final long GRACE_BUFFER_MINUTES = 2L;
    private static final long OFFLINE_SYNC_GRACE_HOURS = 24L;

    private final ExamSessionRepository examSessionRepository;
    private final SessionService sessionService;

    @Scheduled(fixedDelayString = "${app.session.timeout-check-ms:300000}")
    public void finalizeExpiredSessions() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime standardCutoff = now.minusMinutes(GRACE_BUFFER_MINUTES);
        OffsetDateTime offlineCutoff = now.minusHours(OFFLINE_SYNC_GRACE_HOURS);
        List<Long> expiredIds = examSessionRepository.findExpiredInProgressSessionIds(
                standardCutoff, offlineCutoff, PageRequest.of(0, BATCH_SIZE));
        if (expiredIds == null || expiredIds.isEmpty()) {
            return;
        }

        int finalized = 0;
        for (Long sessionId : expiredIds) {
            try {
                if (sessionService.finalizeTimedOutSession(sessionId)) {
                    finalized++;
                }
            } catch (Exception ex) {
                log.error("Failed to auto-finalize expired session id={}: {}", sessionId, ex.getMessage(), ex);
            }
        }
        if (finalized > 0) {
            log.info("Auto-finalized {} expired IN_PROGRESS exam sessions to TIMED_OUT", finalized);
        }
    }
}
