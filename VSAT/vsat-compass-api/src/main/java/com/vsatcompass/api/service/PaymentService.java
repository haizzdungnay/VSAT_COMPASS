package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.CassoWebhookPayload;
import com.vsatcompass.api.dto.request.CreatePaymentOrderRequest;
import com.vsatcompass.api.dto.request.SepayWebhookPayload;
import com.vsatcompass.api.dto.response.PaymentOrderResponse;
import com.vsatcompass.api.dto.response.TransactionResponse;
import com.vsatcompass.api.dto.response.WebhookProcessResponse;

public interface PaymentService {

    PaymentOrderResponse createOrder(Long userId, CreatePaymentOrderRequest request);

    PaymentOrderResponse getOrderStatus(Long userId, String orderCode);

    PaymentOrderResponse cancelOrder(Long userId, String orderCode);

    WebhookProcessResponse handleSepayWebhookRaw(
            String authorizationHeader,
            String rawBody);

    WebhookProcessResponse handleCassoWebhookRaw(
            String secureTokenHeader,
            String rawBody);

    WebhookProcessResponse handleSepayWebhook(
            String authorizationHeader,
            SepayWebhookPayload payload,
            String rawBody);

    WebhookProcessResponse handleCassoWebhook(
            String secureTokenHeader,
            CassoWebhookPayload payload,
            String rawBody);

    TransactionResponse adminApproveTransaction(Long adminUserId, Long transactionId, String note);

    TransactionResponse adminRejectTransaction(Long adminUserId, Long transactionId, String note);
}
