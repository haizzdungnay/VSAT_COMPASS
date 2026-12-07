package com.vsatcompass.api.dto.response;

import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.PackageType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackageDetailResponse {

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
    private List<IncludedExamItem> exams;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class IncludedExamItem {
        private Long id;
        private String examCode;
        private String title;
        private Long subjectId;
        private Difficulty difficulty;
        private ExamPricingType pricingType;
        private BigDecimal price;
    }
}
