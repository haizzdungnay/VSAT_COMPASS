package com.vsatcompass.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.email")
public class EmailProperties {

    private String provider = "log";
    private String from = "V-SAT Compass <no-reply@vsatcompass.vn>";
    private String frontendBaseUrl = "http://localhost:5173";
    private boolean logSensitiveCodes = false;
    private Resend resend = new Resend();

    @Getter
    @Setter
    public static class Resend {
        private String apiKey = "";
        private String baseUrl = "https://api.resend.com";
    }
}
