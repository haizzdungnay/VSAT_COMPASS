package com.vsatcompass.api.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class CassoWebhookPayload {

    private Integer error;
    private List<CassoTransactionItem> data;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CassoTransactionItem {
        private Long id;
        private String tid;
        private String description;
        private BigDecimal amount;
        private String when;
        private String subAccId;
        private String bankSubAccId;
    }
}
