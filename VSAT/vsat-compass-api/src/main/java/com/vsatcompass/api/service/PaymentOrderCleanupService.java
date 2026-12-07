package com.vsatcompass.api.service;

import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentOrderCleanupService {

    private final TransactionRepository transactionRepository;

    @Scheduled(fixedDelayString = "${app.payment.expire-check-ms:300000}")
    @Transactional
    public void expireOverdueOrders() {
        int expired = transactionRepository.expireOverduePendingTransactions(
                TransactionStatus.PENDING,
                TransactionStatus.EXPIRED,
                OffsetDateTime.now());
        if (expired > 0) {
            log.info("Expired {} overdue VietQR payment orders", expired);
        }
    }
}
