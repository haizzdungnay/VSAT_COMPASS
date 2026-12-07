package com.vsatcompass.api.controller.commerce;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsatcompass.api.dto.request.CassoWebhookPayload;
import com.vsatcompass.api.dto.request.SepayWebhookPayload;
import com.vsatcompass.api.dto.response.WebhookProcessResponse;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments/webhook")
@RequiredArgsConstructor
@Tag(name = "Payment Webhooks", description = "Automated bank transfer webhooks (SePay & Casso)")
public class PaymentWebhookController {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    @PostMapping("/sepay")
    @Operation(summary = "Receive SePay incoming bank transfer webhook")
    public ResponseEntity<WebhookProcessResponse> handleSepay(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader,
            @RequestBody(required = false) String rawBody) {
        SepayWebhookPayload payload = parseJson(rawBody, SepayWebhookPayload.class);
        WebhookProcessResponse result = paymentService.handleSepayWebhook(authorizationHeader, payload, rawBody);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/casso")
    @Operation(summary = "Receive Casso incoming bank transfer webhook")
    public ResponseEntity<WebhookProcessResponse> handleCasso(
            @RequestHeader(value = "secure-token", required = false) String secureTokenHeader,
            @RequestBody(required = false) String rawBody) {
        CassoWebhookPayload payload = parseJson(rawBody, CassoWebhookPayload.class);
        WebhookProcessResponse result = paymentService.handleCassoWebhook(secureTokenHeader, payload, rawBody);
        return ResponseEntity.ok(result);
    }

    private <T> T parseJson(String rawBody, Class<T> type) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawBody, type);
        } catch (JsonProcessingException ex) {
            throw AppException.badRequest("Invalid webhook JSON payload");
        }
    }
}
