package com.vsatcompass.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    private String provider = "SEPAY";
    private int orderTtlMinutes = 15;
    private long expireCheckMs = 300_000L;
    private VietQr vietqr = new VietQr();
    private Sepay sepay = new Sepay();
    private Casso casso = new Casso();

    @Getter
    @Setter
    public static class VietQr {
        private String bankCode = "";
        private String accountNumber = "";
        private String accountName = "";
        private String qrBaseUrl = "https://img.vietqr.io/image";
        private String template = "compact2";
    }

    @Getter
    @Setter
    public static class Sepay {
        private String apiKey = "";
    }

    @Getter
    @Setter
    public static class Casso {
        private String secureToken = "";
    }
}
