package com.vsatcompass.api.service;

public interface EmailService {

    void sendPasswordReset(String toEmail, String fullName, String resetToken, int ttlMinutes);

    void sendEmailVerificationOtp(String toEmail, String fullName, String otpCode, int ttlMinutes);
}
