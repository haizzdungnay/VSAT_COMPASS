package com.vsatcompass.api.controller.commerce;

import com.vsatcompass.api.dto.response.WebhookProcessResponse;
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

    @PostMapping("/sepay")
    @Operation(summary = "Receive SePay incoming bank transfer webhook")
    public ResponseEntity<WebhookProcessResponse> handleSepay(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader,
            @RequestBody(required = false) String rawBody) {
        WebhookProcessResponse result = paymentService.handleSepayWebhookRaw(authorizationHeader, rawBody);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/casso")
    @Operation(summary = "Receive Casso incoming bank transfer webhook")
    public ResponseEntity<WebhookProcessResponse> handleCasso(
            @RequestHeader(value = "secure-token", required = false) String secureTokenHeader,
            @RequestBody(required = false) String rawBody) {
        WebhookProcessResponse result = paymentService.handleCassoWebhookRaw(secureTokenHeader, rawBody);
        return ResponseEntity.ok(result);
    }
}
