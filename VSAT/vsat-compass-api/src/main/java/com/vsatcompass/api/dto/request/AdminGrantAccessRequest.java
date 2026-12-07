package com.vsatcompass.api.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminGrantAccessRequest {

    @NotNull(message = "userId is required")
    private Long userId;

    private Long examId;

    private Long packageId;

    @Positive(message = "durationDays must be positive")
    private Integer durationDays;

    @Positive(message = "maxAttempts must be positive")
    private Integer maxAttempts;

    @DecimalMin(value = "0.0", inclusive = true, message = "amount must be >= 0")
    private BigDecimal amount;

    @Size(max = 500)
    private String note;
}
