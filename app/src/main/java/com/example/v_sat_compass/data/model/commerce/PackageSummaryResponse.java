package com.example.v_sat_compass.data.model.commerce;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

public class PackageSummaryResponse {
    @SerializedName("id")
    private Long id;

    @SerializedName("code")
    private String code;

    @SerializedName("name")
    private String name;

    @SerializedName("description")
    private String description;

    @SerializedName("packageType")
    private String packageType;

    @SerializedName("subjectId")
    private Long subjectId;

    @SerializedName("price")
    private BigDecimal price;

    @SerializedName("originalPrice")
    private BigDecimal originalPrice;

    @SerializedName("examCount")
    private Integer examCount;

    @SerializedName("durationDays")
    private Integer durationDays;

    @SerializedName("aiDailyQuota")
    private Integer aiDailyQuota;

    @SerializedName("isActive")
    private Boolean isActive;

    @SerializedName("createdAt")
    private String createdAt;

    @SerializedName("updatedAt")
    private String updatedAt;

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getPackageType() { return packageType; }
    public Long getSubjectId() { return subjectId; }
    public Long getPrice() { return price != null ? price.longValue() : null; }
    public Long getOriginalPrice() { return originalPrice != null ? originalPrice.longValue() : null; }
    public Integer getExamCount() { return examCount; }
    public Integer getDurationDays() { return durationDays; }
    public Integer getAiDailyQuota() { return aiDailyQuota; }
    public Boolean getIsActive() { return isActive; }
    public boolean isActive() { return Boolean.TRUE.equals(isActive); }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
}
