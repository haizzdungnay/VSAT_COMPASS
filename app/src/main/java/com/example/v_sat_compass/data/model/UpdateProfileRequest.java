package com.example.v_sat_compass.data.model;

import com.google.gson.annotations.SerializedName;

public class UpdateProfileRequest {
    @SerializedName("fullName")
    private String fullName;

    @SerializedName("email")
    private String email;

    @SerializedName("phone")
    private String phone;

    @SerializedName("currentPassword")
    private String currentPassword;

    @SerializedName("gender")
    private String gender;

    @SerializedName("dateOfBirth")
    private String dateOfBirth;

    @SerializedName("avatarUrl")
    private String avatarUrl;

    public UpdateProfileRequest(String fullName, String email, String phone, String currentPassword) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.currentPassword = (currentPassword != null && !currentPassword.isEmpty())
                ? currentPassword : null;
    }

    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getCurrentPassword() { return currentPassword; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
}
