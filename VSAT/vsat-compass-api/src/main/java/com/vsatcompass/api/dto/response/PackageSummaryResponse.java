package com.vsatcompass.api.dto.response;

import com.vsatcompass.api.entity.enums.PackageType;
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
public class PackageSummaryResponse {

    private Long id;
    private String code;
    private String name;
    private String description;
    private PackageType packageType;
    private Long subjectId;
    private BigDecimal price;
    private BigDecimal originalPrice;
    private Integer examCount;
    private Integer durationDays;
    private Integer aiDailyQuota;
    private Boolean isActive;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
