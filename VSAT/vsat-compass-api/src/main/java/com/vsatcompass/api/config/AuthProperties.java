package com.vsatcompass.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

    private int passwordResetTtlMinutes = 15;
    private int emailVerifyTtlMinutes = 15;
    private int emailVerifyMaxAttempts = 5;
    private int tokenCooldownSeconds = 60;
    private int tokenMaxPerHour = 5;
    private boolean requireEmailVerifiedForPurchase = false;
    private boolean autoSendVerificationOnRegister = false;
    private Google google = new Google();

    @Getter
    @Setter
    public static class Google {
        private String clientIds = "";
        private String jwksUrl = "https://www.googleapis.com/oauth2/v3/certs";
    }
}
