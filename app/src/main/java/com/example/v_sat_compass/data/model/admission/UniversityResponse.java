package com.example.v_sat_compass.data.model.admission;

import com.google.gson.annotations.SerializedName;

public class UniversityResponse {
    @SerializedName("id")
    private Long id;

    @SerializedName("code")
    private String code;

    @SerializedName("name")
    private String name;

    @SerializedName("region")
    private String region;

    @SerializedName("website")
    private String website;

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getRegion() { return region; }
    public String getWebsite() { return website; }
}
