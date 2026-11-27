package com.vsatcompass.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScoringProfileResponse {

    private Long id;
    private String code;
    private String name;
    private BigDecimal maxRawScore;
    private Map<String, Object> rules;
    private String scaledMethod;
    private Integer version;
    private Boolean isActive;
}
