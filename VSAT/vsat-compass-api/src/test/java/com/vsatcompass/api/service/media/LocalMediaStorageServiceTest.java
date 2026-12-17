package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LocalMediaStorageService — Public/private storage & HMAC signed URL tests")
class LocalMediaStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalMediaStorageService storageService;

    @BeforeEach
    void setUp() {
        MediaProperties props = new MediaProperties();
        props.getStorage().setProvider("local");
        props.getStorage().setLocalDir(tempDir.toString());
        props.getStorage().setPresignTtlSeconds(180);
        storageService = new LocalMediaStorageService(props, "test-jwt-secret-key-for-media-hmac-123456");
    }

    @Test
    @DisplayName("Uploads public image and resolves stored file")
    void uploadPublic_andResolve_succeeds() throws Exception {
        byte[] content = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String key = "images/questions/2026/12/sample.png";

        var stored = storageService.uploadPublic(key, content, "image/png");
        assertThat(stored.objectKey()).isEqualTo(key);
        assertThat(stored.publicUrl()).isEqualTo("/api/v1/media/public/" + key);

        Path resolved = storageService.resolvePublicFile(key);
        assertThat(Files.readAllBytes(resolved)).isEqualTo(content);
    }

    @Test
    @DisplayName("Uploads private audio, verifies signed URL, and rejects expired or tampered signatures")
    void uploadPrivate_signedUrlVerification_enforcesHmacAndExpiry() throws Exception {
        byte[] mp3 = new byte[]{'I', 'D', '3', 0x03, 0x00, 0x01, 0x02};
        String key = "audio/exams/2026/12/listening.mp3";

        var stored = storageService.uploadPrivate(key, mp3, "audio/mpeg");
        assertThat(stored.objectKey()).isEqualTo(key);
        assertThat(stored.publicUrl()).isNull();

        var presigned = storageService.createPresignedGetUrl(key, Duration.ofSeconds(120));
        assertThat(presigned.expiresInSeconds()).isEqualTo(120L);
        assertThat(presigned.url()).startsWith("/api/v1/media/stream?");

        Map<String, String> params = parseQueryParams(presigned.url());
        long exp = Long.parseLong(params.get("exp"));
        String sig = params.get("sig");

        Path resolved = storageService.resolveVerifiedPrivateFile(params.get("key"), exp, sig);
        assertThat(Files.readAllBytes(resolved)).isEqualTo(mp3);

        // Tampered signature rejected
        assertThatThrownBy(() -> storageService.resolveVerifiedPrivateFile(key, exp, sig + "tampered"))
                .isInstanceOf(AppException.class);

        // Tampered expiry rejected
        assertThatThrownBy(() -> storageService.resolveVerifiedPrivateFile(key, exp + 60, sig))
                .isInstanceOf(AppException.class);

        // Expired timestamp rejected
        assertThatThrownBy(() -> storageService.resolveVerifiedPrivateFile(key, 1000L, sig))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Rejects blank jwtSecret on startup (fail-fast)")
    void constructor_blankJwtSecret_throwsIllegalState() {
        MediaProperties props = new MediaProperties();
        assertThatThrownBy(() -> new LocalMediaStorageService(props, "   "))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Rejects path traversal in object keys")
    void pathTraversal_isRejected() {
        assertThatThrownBy(() -> storageService.uploadPublic("../../outside.png", new byte[]{1, 2}, "image/png"))
                .isInstanceOf(AppException.class);
        assertThatThrownBy(() -> storageService.resolvePublicFile("../secret.png"))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("P1-6: uses dedicated media.signing-secret when configured, independent of jwt.secret")
    void separateMediaSigningSecret_independentFromJwtSecret() throws Exception {
        MediaProperties props = new MediaProperties();
        props.getStorage().setProvider("local");
        props.getStorage().setLocalDir(tempDir.toString());
        props.setSigningSecret("dedicated-media-signing-secret-2026");

        LocalMediaStorageService dedicated = new LocalMediaStorageService(props, "dedicated-media-signing-secret-2026", "different-jwt-secret");
        byte[] mp3 = new byte[]{'I', 'D', '3', 0x03};
        String key = "audio/exams/2026/12/dedicated.mp3";
        dedicated.uploadPrivate(key, mp3, "audio/mpeg");

        var presigned = dedicated.createPresignedGetUrl(key, Duration.ofSeconds(120));
        Map<String, String> params = parseQueryParams(presigned.url());
        long exp = Long.parseLong(params.get("exp"));
        String sig = params.get("sig");

        // Verifies under dedicated signing secret, rejected under fallback jwtSecret-only instance
        assertThat(dedicated.resolveVerifiedPrivateFile(key, exp, sig)).exists();
        assertThatThrownBy(() -> storageService.resolveVerifiedPrivateFile(key, exp, sig))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("prod profile requires dedicated MEDIA_SIGNING_SECRET and refuses jwt.secret fallback")
    void prodProfile_blankMediaSigningSecret_throwsIllegalState() {
        MediaProperties props = new MediaProperties();
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        assertThatThrownBy(() -> new LocalMediaStorageService(props, "", "jwt-secret-only", prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MEDIA_SIGNING_SECRET");
    }

    private Map<String, String> parseQueryParams(String url) {
        String query = url.substring(url.indexOf('?') + 1);
        Map<String, String> map = new HashMap<>();
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
            String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            map.put(k, v);
        }
        return map;
    }
}
