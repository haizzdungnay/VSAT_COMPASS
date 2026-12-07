package com.vsatcompass.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebhookProcessResponse {

    private boolean success;
    private boolean processed;
    private String status;
    private String orderCode;
    private String reason;
    private int processedCount;
}
