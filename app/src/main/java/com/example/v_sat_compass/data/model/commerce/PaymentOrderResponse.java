package com.example.v_sat_compass.data.model.commerce;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

public class PaymentOrderResponse {
    @SerializedName("transactionId")
    private Long transactionId;

    @SerializedName("orderCode")
    private String orderCode;

    @SerializedName("amount")
    private BigDecimal amount;

    @SerializedName("status")
    private String status;

    @SerializedName("examId")
    private Long examId;

    @SerializedName("packageId")
    private Long packageId;

    @SerializedName("itemName")
    private String itemName;

    @SerializedName("paymentMethod")
    private String paymentMethod;

    @SerializedName("provider")
    private String provider;

    @SerializedName("bankCode")
    private String bankCode;

    @SerializedName("accountNumber")
    private String accountNumber;

    @SerializedName("accountName")
    private String accountName;

    @SerializedName("transferContent")
    private String transferContent;

    @SerializedName("qrImageUrl")
    private String qrImageUrl;

    @SerializedName("expiresAt")
    private String expiresAt;

    @SerializedName("paidAt")
    private String paidAt;

    @SerializedName("createdAt")
    private String createdAt;

    public Long getTransactionId() { return transactionId; }
    public String getOrderCode() { return orderCode; }
    public Long getAmount() { return amount != null ? amount.longValue() : null; }
    public String getStatus() { return status; }
    public Long getExamId() { return examId; }
    public Long getPackageId() { return packageId; }
    public String getItemName() { return itemName; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getProvider() { return provider; }
    public String getBankCode() { return bankCode; }
    public String getAccountNumber() { return accountNumber; }
    public String getAccountName() { return accountName; }
    public String getTransferContent() { return transferContent; }
    public String getQrImageUrl() { return qrImageUrl; }
    public String getExpiresAt() { return expiresAt; }
    public String getPaidAt() { return paidAt; }
    public String getCreatedAt() { return createdAt; }

    public boolean isCompleted() {
        return "COMPLETED".equalsIgnoreCase(status);
    }

    public boolean isPending() {
        return "PENDING".equalsIgnoreCase(status);
    }
}
