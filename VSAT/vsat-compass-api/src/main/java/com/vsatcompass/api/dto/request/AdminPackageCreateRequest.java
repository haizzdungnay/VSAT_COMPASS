package com.vsatcompass.api.dto.request;

import com.vsatcompass.api.entity.enums.PackageType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
public class AdminPackageCreateRequest {

    @NotBlank(message = "code is required")
    @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,49}$",
            message = "code must match ^[A-Z][A-Z0-9_]{2,49}$")
    private String code;

    @NotBlank(message = "name is required")
    @Size(max = 200)
    private String name;

    @Size(max = 5000)
    private String description;

    @NotNull(message = "packageType is required")
    private PackageType packageType;

    private Long subjectId;

    @NotNull(message = "price is required")
    @DecimalMin(value = "0.0", inclusive = true, message = "price must be >= 0")
    private BigDecimal price;

    @DecimalMin(value = "0.0", inclusive = true, message = "originalPrice must be >= 0")
    private BigDecimal originalPrice;

    @Positive(message = "durationDays must be positive")
    private Integer durationDays;

    @Positive(message = "aiDailyQuota must be positive")
    private Integer aiDailyQuota;

    private Boolean isActive;

    private List<Long> examIds;
}
