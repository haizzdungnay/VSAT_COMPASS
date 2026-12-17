package com.vsatcompass.api.dto.response;

import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransactionResponse {

    private Long id;
    private String transactionCode;
    private Long userId;
    private TransactionType transactionType;
    private BigDecimal amount;
    private Long receivedAmount;
    private TransactionStatus status;
    private Long examId;
    private Long packageId;
    private String description;
    private String paymentMethod;
    private String provider;
    private String providerTxId;
    private OffsetDateTime expiresAt;
    private OffsetDateTime paidAt;
    private OffsetDateTime createdAt;
}
