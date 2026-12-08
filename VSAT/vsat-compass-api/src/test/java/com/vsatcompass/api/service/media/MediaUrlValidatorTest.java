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
