package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

public class UserProfile {
    @SerializedName("id")
    private Long id;

    @SerializedName("email")
    private String email;

    @SerializedName("fullName")
    private String fullName;

    @SerializedName("phone")
    private String phone;

    @SerializedName("gender")
    private String gender;

    @SerializedName("dateOfBirth")
    private String dateOfBirth;

    @SerializedName("role")
    private String role;

    @SerializedName("status")
    private String status;

    @SerializedName("avatarUrl")
    private String avatarUrl;

    @SerializedName("emailVerified")
    private Boolean emailVerified;

    @SerializedName("leaderboardOptIn")
    private Boolean leaderboardOptIn;

    @SerializedName("hasGoogleLinked")
    private Boolean hasGoogleLinked;

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getGender() { return gender; }
    public String getDateOfBirth() { return dateOfBirth; }
    public String getRole() { return role; }
    public String getStatus() { return status; }
    public String getAvatarUrl() { return avatarUrl; }
    public Boolean getEmailVerified() { return emailVerified; }
    public boolean isEmailVerified() { return Boolean.TRUE.equals(emailVerified); }
    public Boolean getLeaderboardOptIn() { return leaderboardOptIn; }
    public Boolean getHasGoogleLinked() { return hasGoogleLinked; }
}
