package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MediaUrlValidator — SSRF, dangerous schemes, and allowlist tests")
class MediaUrlValidatorTest {

    @Test
    @DisplayName("Accepts valid https URLs when allowlist is empty and rejects dangerous schemes / SSRF targets")
    void validateMediaUrl_blocksDangerousSchemesAndInternalHosts() {
        MediaProperties props = new MediaProperties();
        MediaUrlValidator validator = new MediaUrlValidator(props);

        assertThat(validator.validateAndNormalizeMediaUrl("  https://cdn.vsatcompass.vn/img/q1.png  ", "imageUrl"))
                .isEqualTo("https://cdn.vsatcompass.vn/img/q1.png");
        assertThat(validator.validateAndNormalizeMediaUrl("   ", "imageUrl")).isNull();

        String[] rejected = new String[]{
                "javascript:alert(1)",
                "data:text/html,<script>alert(1)</script>",
                "file:///etc/passwd",
                "http://cdn.vsatcompass.vn/img/q1.png",
                "https://localhost/audio.mp3",
                "https://127.0.0.1/audio.mp3",
                "https://169.254.169.254/latest/meta-data/",
                "https://10.0.0.5/internal.png",
                "https://192.168.1.10/internal.png",
                "https://172.16.0.10/internal.png",
                "https://[::1]/internal.png",
                "https://[::ffff:100.64.0.1]/a.png",
                "https://[::ffff:0.1.2.3]/a.png",
                "https://[::ffff:240.0.0.1]/a.png",
                "https://[64:ff9b::10.0.0.1]/a.png",
                "https://127.0.0.0x1/a.png",
                "https://169.254.0xa9fe/latest/meta-data/",
                "https://012.0.0.1/a.png",
                "https://2130706433/a.png",
                "https://metadata.google.internal/computeMetadata/v1/"
        };

        for (String bad : rejected) {
            assertThatThrownBy(() -> validator.validateAndNormalizeMediaUrl(bad, "imageUrl"))
                    .as("Expected rejection for: " + bad)
                    .isInstanceOf(AppException.class)
                    .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));
        }
    }

    @Test
    @DisplayName("Enforces allowed-url-hosts allowlist when configured and allows Google avatar host for avatars")
    void validateMediaUrl_enforcesHostAllowlist() {
        MediaProperties props = new MediaProperties();
        props.setAllowedUrlHosts("cdn.vsatcompass.vn");
        props.setAvatarAllowedUrlHosts("lh3.googleusercontent.com");
        MediaUrlValidator validator = new MediaUrlValidator(props);

        assertThat(validator.validateAndNormalizeMediaUrl("https://cdn.vsatcompass.vn/img/a.png", "imageUrl"))
                .isEqualTo("https://cdn.vsatcompass.vn/img/a.png");

        assertThatThrownBy(() -> validator.validateAndNormalizeMediaUrl("https://evil.com/a.png", "imageUrl"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));

        assertThat(validator.validateAndNormalizeAvatarUrl("https://lh3.googleusercontent.com/a/photo"))
                .isEqualTo("https://lh3.googleusercontent.com/a/photo");

        assertThatThrownBy(() -> validator.validateAndNormalizeAvatarUrl("https://evil.com/avatar.jpg"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("P1-6: allowlist requires exact host match unless entry starts with leading dot (.domain)")
    void validateMediaUrl_exactVsDotSubdomainMatch() {
        MediaProperties props = new MediaProperties();
        props.setAllowedUrlHosts("cdn.vsatcompass.vn,.assets.vsatcompass.vn");
        MediaUrlValidator validator = new MediaUrlValidator(props);

        // Exact host allowed, unauthorized subdomain of exact entry rejected
        assertThat(validator.validateAndNormalizeMediaUrl("https://cdn.vsatcompass.vn/a.png", "imageUrl"))
                .isEqualTo("https://cdn.vsatcompass.vn/a.png");
        assertThatThrownBy(() -> validator.validateAndNormalizeMediaUrl("https://evil.cdn.vsatcompass.vn/a.png", "imageUrl"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));

        // Leading dot entry allows subdomains and apex
        assertThat(validator.validateAndNormalizeMediaUrl("https://img.assets.vsatcompass.vn/b.png", "imageUrl"))
                .isEqualTo("https://img.assets.vsatcompass.vn/b.png");
        assertThat(validator.validateAndNormalizeMediaUrl("https://assets.vsatcompass.vn/c.png", "imageUrl"))
                .isEqualTo("https://assets.vsatcompass.vn/c.png");
    }

    @Test
    @DisplayName("Allows local relative /api/v1/media/public/ URL only when provider=local")
    void validateMediaUrl_localRelativePathAllowedOnlyInLocalProvider() {
        MediaProperties localProps = new MediaProperties();
        localProps.getStorage().setProvider("local");
        MediaUrlValidator localValidator = new MediaUrlValidator(localProps);

        String localUrl = "/api/v1/media/public/images/questions/2026/12/test.png";
        assertThat(localValidator.validateAndNormalizeMediaUrl(localUrl, "imageUrl")).isEqualTo(localUrl);

        assertThatThrownBy(() -> localValidator.validateAndNormalizeMediaUrl(
                "/api/v1/media/public/../../etc/passwd", "imageUrl"))
                .isInstanceOf(AppException.class);

        MediaProperties s3Props = new MediaProperties();
        s3Props.getStorage().setProvider("s3");
        MediaUrlValidator s3Validator = new MediaUrlValidator(s3Props);

        assertThatThrownBy(() -> s3Validator.validateAndNormalizeMediaUrl(localUrl, "imageUrl"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("When requireUrlHostAllowlist=true, blocks unconfigured external https domains while keeping local public & Google avatar")
    void validateMediaUrl_requireAllowlistInProd() {
        MediaProperties props = new MediaProperties();
        props.setRequireUrlHostAllowlist(true);
        props.getStorage().setProvider("local");
        MediaUrlValidator validator = new MediaUrlValidator(props);

        assertThat(validator.validateAndNormalizeMediaUrl("/api/v1/media/public/images/questions/2026/12/a.png", "imageUrl"))
                .isEqualTo("/api/v1/media/public/images/questions/2026/12/a.png");

        assertThat(validator.validateAndNormalizeAvatarUrl("https://lh3.googleusercontent.com/a/photo"))
                .isEqualTo("https://lh3.googleusercontent.com/a/photo");

        assertThatThrownBy(() -> validator.validateAndNormalizeMediaUrl("https://evil.com/img.png", "imageUrl"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_URL_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("Validates audioObjectKey format and blocks path traversal")
    void validateAudioObjectKey_checksFormat() {
        MediaUrlValidator validator = MediaUrlValidator.defaultValidator();

        assertThat(validator.validateAndNormalizeAudioObjectKey("audio/exams/2026/12/sample.mp3"))
                .isEqualTo("audio/exams/2026/12/sample.mp3");
        assertThat(validator.validateAndNormalizeAudioObjectKey("  ")).isNull();

        assertThatThrownBy(() -> validator.validateAndNormalizeAudioObjectKey("../audio/exams/test.mp3"))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> validator.validateAndNormalizeAudioObjectKey("images/questions/test.png"))
                .isInstanceOf(AppException.class);
    }
}
