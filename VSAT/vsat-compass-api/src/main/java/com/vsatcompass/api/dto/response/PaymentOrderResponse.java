package com.vsatcompass.api.dto.response;

import com.vsatcompass.api.entity.enums.TransactionStatus;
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
public class PaymentOrderResponse {

    private Long transactionId;
    private String orderCode;
    private BigDecimal amount;
    private TransactionStatus status;
    private Long examId;
    private Long packageId;
    private String itemName;
    private String paymentMethod;
    private String provider;
    private String bankCode;
    private String accountNumber;
    private String accountName;
    private String transferContent;
    private String qrImageUrl;
    private OffsetDateTime expiresAt;
    private OffsetDateTime paidAt;
    private OffsetDateTime createdAt;
}
