package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Pattern;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.media.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalMediaStorageService implements MediaStorageService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String HMAC_CONTEXT = "vsat-media-stream-v1";
    private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9/_\\-.]+$");

    private final MediaProperties mediaProperties;
    private final byte[] signingKeyBytes;

    public LocalMediaStorageService(MediaProperties mediaProperties, String jwtSecret) {
        this(mediaProperties, mediaProperties != null ? mediaProperties.getSigningSecret() : null, jwtSecret, null);
    }

    public LocalMediaStorageService(
            MediaProperties mediaProperties,
            String mediaSigningSecret,
            String jwtSecret) {
        this(mediaProperties, mediaSigningSecret, jwtSecret, null);
    }

    @Autowired
    public LocalMediaStorageService(
            MediaProperties mediaProperties,
            @Value("${app.media.signing-secret:}") String mediaSigningSecret,
            @Value("${app.jwt.secret:}") String jwtSecret,
            Environment environment) {
        this.mediaProperties = mediaProperties;
        String effectiveSecret = (mediaSigningSecret != null && !mediaSigningSecret.isBlank())
                ? mediaSigningSecret.trim()
                : (mediaProperties != null && mediaProperties.getSigningSecret() != null
                        && !mediaProperties.getSigningSecret().isBlank()
                        ? mediaProperties.getSigningSecret().trim()
                        : null);
        if (effectiveSecret == null) {
            boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
            if (isProd) {
                throw new IllegalStateException(
                        "MEDIA_SIGNING_SECRET must be explicitly configured when running with the prod profile");
            }
            if (jwtSecret == null || jwtSecret.isBlank()) {
                throw new IllegalStateException(
                        "MEDIA_SIGNING_SECRET (or JWT_SECRET fallback) must be configured for LocalMediaStorageService");
            }
            log.warn("app.media.signing-secret is unset; falling back to app.jwt.secret for local media HMAC signing. "
                    + "Configure a dedicated MEDIA_SIGNING_SECRET in production.");
            effectiveSecret = jwtSecret;
        }
        this.signingKeyBytes = sha256((effectiveSecret + ":" + HMAC_CONTEXT).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public StoredMediaObject uploadPublic(String objectKey, byte[] content, String contentType) {
        String normalizedKey = sanitizeKey(objectKey);
        Path target = resolveUnder(publicRoot(), normalizedKey);
        writeFile(target, content);
        String baseUrl = stripTrailingSlash(mediaProperties.getStorage().getLocalPublicBaseUrl());
        return new StoredMediaObject(normalizedKey, baseUrl + "/" + normalizedKey);
    }

    @Override
    public StoredMediaObject uploadPrivate(String objectKey, byte[] content, String contentType) {
        String normalizedKey = sanitizeKey(objectKey);
        Path target = resolveUnder(privateRoot(), normalizedKey);
        writeFile(target, content);
        return new StoredMediaObject(normalizedKey, null);
    }

    @Override
    public PresignedMediaUrl createPresignedGetUrl(String objectKey) {
        long ttlSeconds = mediaProperties.getStorage().getPresignTtlSeconds() > 0
                ? mediaProperties.getStorage().getPresignTtlSeconds()
                : 180L;
        return createPresignedGetUrl(objectKey, Duration.ofSeconds(ttlSeconds));
    }

    @Override
    public PresignedMediaUrl createPresignedGetUrl(String objectKey, Duration ttl) {
        String normalizedKey = sanitizeKey(objectKey);
        long ttlSeconds = (ttl != null && !ttl.isZero() && !ttl.isNegative())
                ? ttl.getSeconds()
                : mediaProperties.getStorage().getPresignTtlSeconds();
        if (ttlSeconds <= 0) {
            ttlSeconds = 180L;
        }
        long exp = Instant.now().getEpochSecond() + ttlSeconds;
        String sig = sign(normalizedKey, exp);
        String streamBaseUrl = stripTrailingSlash(mediaProperties.getStorage().getLocalStreamBaseUrl());
        String encodedKey = URLEncoder.encode(normalizedKey, StandardCharsets.UTF_8);
        String url = streamBaseUrl + "?key=" + encodedKey + "&exp=" + exp + "&sig=" + sig;
        return new PresignedMediaUrl(url, ttlSeconds);
    }

    public Path resolvePublicFile(String objectKey) {
        String normalizedKey = sanitizeKey(objectKey);
        Path path = resolveUnder(publicRoot(), normalizedKey);
        if (!Files.isRegularFile(path)) {
            throw AppException.notFound("MediaFile", normalizedKey);
        }
        return path;
    }

    public Path resolveVerifiedPrivateFile(String objectKey, long exp, String sig) {
        if (sig == null || sig.isBlank()) {
            throw AppException.forbidden("Liên kết audio không hợp lệ hoặc đã hết hạn");
        }
        String normalizedKey;
        try {
            normalizedKey = sanitizeKey(objectKey);
        } catch (AppException ex) {
            throw AppException.forbidden("Liên kết audio không hợp lệ hoặc đã hết hạn");
        }

        if (Instant.now().getEpochSecond() > exp) {
            throw AppException.forbidden("Liên kết audio đã hết hạn, vui lòng phát lại");
        }

        String expectedSig = sign(normalizedKey, exp);
        boolean matches = MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                sig.trim().getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            throw AppException.forbidden("Chữ ký liên kết audio không hợp lệ");
        }

        Path path = resolveUnder(privateRoot(), normalizedKey);
        if (!Files.isRegularFile(path)) {
            throw AppException.notFound("MediaFile", normalizedKey);
        }
        return path;
    }

    private Path publicRoot() {
        return rootDir().resolve("public").normalize();
    }

    private Path privateRoot() {
        return rootDir().resolve("private").normalize();
    }

    private Path rootDir() {
        String configured = mediaProperties.getStorage().getLocalDir();
        String dir = (configured == null || configured.isBlank()) ? "./uploads" : configured.trim();
        return Path.of(dir).toAbsolutePath().normalize();
    }

    private Path resolveUnder(Path baseDir, String normalizedKey) {
        Path resolved = baseDir.resolve(normalizedKey).toAbsolutePath().normalize();
        if (!resolved.startsWith(baseDir)) {
            throw AppException.forbidden("Đường dẫn tệp không hợp lệ");
        }
        return resolved;
    }

    private String sanitizeKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw AppException.badRequest("objectKey không được rỗng");
        }
        String trimmed = objectKey.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.contains("..")
                || trimmed.contains("\\")
                || !SAFE_KEY_PATTERN.matcher(trimmed).matches()) {
            throw AppException.badRequest("objectKey chứa ký tự không hợp lệ");
        }
        return trimmed;
    }

    private void writeFile(Path target, byte[] content) {
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể lưu tệp media cục bộ", ex);
        }
    }

    private String sign(String objectKey, long exp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingKeyBytes, HMAC_ALGORITHM));
            byte[] raw = mac.doFinal((objectKey + "|" + exp).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể ký URL media", ex);
        }
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String stripTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
