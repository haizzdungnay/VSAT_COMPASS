package com.vsatcompass.api.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.media")
public class MediaProperties {

    private long maxImageBytes = 5L * 1024 * 1024;
    private long maxAvatarBytes = 2L * 1024 * 1024;
    private long maxAudioBytes = 10L * 1024 * 1024;
    private String allowedUrlHosts = "";
    private String avatarAllowedUrlHosts = "lh3.googleusercontent.com";
    private boolean requireUrlHostAllowlist = false;
    private String signingSecret = "";
    private Storage storage = new Storage();

    @Getter
    @Setter
    public static class Storage {
        private String provider = "local";
        private String localDir = "./uploads";
        private String localPublicBaseUrl = "/api/v1/media/public";
        private String localStreamBaseUrl = "/api/v1/media/stream";
        private long presignTtlSeconds = 180L;
        private S3 s3 = new S3();
    }

    @Getter
    @Setter
    public static class S3 {
        private String endpoint = "";
        private String region = "auto";
        private String accessKeyId = "";
        private String secretAccessKey = "";
        private String publicBucket = "";
        private String privateBucket = "";
        private String publicBaseUrl = "";
        private boolean pathStyleAccess = true;
    }
}
