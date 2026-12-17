package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.media.storage.provider", havingValue = "s3")
public class S3MediaStorageService implements MediaStorageService {

    private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9/_\\-.]+$");

    private final MediaProperties mediaProperties;

    private S3Client s3Client;
    private S3Presigner s3Presigner;
    private String publicBucket;
    private String privateBucket;
    private String publicBaseUrl;
    private long defaultPresignTtlSeconds;

    @PostConstruct
    void init() {
        MediaProperties.Storage storage = mediaProperties.getStorage();
        MediaProperties.S3 s3 = storage.getS3();

        this.publicBucket = requireText(s3.getPublicBucket(), "MEDIA_S3_PUBLIC_BUCKET");
        this.privateBucket = requireText(s3.getPrivateBucket(), "MEDIA_S3_PRIVATE_BUCKET");
        this.publicBaseUrl = stripTrailingSlash(requireText(s3.getPublicBaseUrl(), "MEDIA_S3_PUBLIC_BASE_URL"));
        String accessKeyId = requireText(s3.getAccessKeyId(), "MEDIA_S3_ACCESS_KEY_ID");
        String secretAccessKey = requireText(s3.getSecretAccessKey(), "MEDIA_S3_SECRET_ACCESS_KEY");

        this.defaultPresignTtlSeconds = storage.getPresignTtlSeconds() > 0 ? storage.getPresignTtlSeconds() : 180L;

        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(accessKeyId, secretAccessKey));
        Region region = Region.of(s3.getRegion() != null && !s3.getRegion().isBlank() ? s3.getRegion().trim() : "auto");
        if ("auto".equalsIgnoreCase(region.id()) && (s3.getEndpoint() == null || s3.getEndpoint().isBlank())) {
            throw new IllegalStateException("MEDIA_S3_ENDPOINT is required when MEDIA_S3_REGION=auto");
        }
        S3Configuration serviceConfig = S3Configuration.builder()
                .pathStyleAccessEnabled(s3.isPathStyleAccess())
                .build();

        S3ClientBuilder clientBuilder = S3Client.builder()
                .credentialsProvider(credentials)
                .region(region)
                .serviceConfiguration(serviceConfig);

        S3Presigner.Builder presignerBuilder = S3Presigner.builder()
                .credentialsProvider(credentials)
                .region(region)
                .serviceConfiguration(serviceConfig);

        if (s3.getEndpoint() != null && !s3.getEndpoint().isBlank()) {
            URI endpointUri = URI.create(s3.getEndpoint().trim());
            clientBuilder.endpointOverride(endpointUri);
            presignerBuilder.endpointOverride(endpointUri);
        }

        this.s3Client = clientBuilder.build();
        this.s3Presigner = presignerBuilder.build();
        log.info("S3MediaStorageService initialized (region={}, publicBucket={}, privateBucket={})",
                region.id(), publicBucket, privateBucket);
    }

    @PreDestroy
    void shutdown() {
        if (s3Presigner != null) {
            s3Presigner.close();
        }
        if (s3Client != null) {
            s3Client.close();
        }
    }

    @Override
    public StoredMediaObject uploadPublic(String objectKey, byte[] content, String contentType) {
        String normalizedKey = normalizeKey(objectKey);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(publicBucket)
                .key(normalizedKey)
                .contentType(contentType)
                .cacheControl("public, max-age=31536000, immutable")
                .build();
        s3Client.putObject(request, RequestBody.fromBytes(content));
        return new StoredMediaObject(normalizedKey, publicBaseUrl + "/" + normalizedKey);
    }

    @Override
    public StoredMediaObject uploadPrivate(String objectKey, byte[] content, String contentType) {
        String normalizedKey = normalizeKey(objectKey);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(privateBucket)
                .key(normalizedKey)
                .contentType(contentType)
                .cacheControl("private, no-store")
                .build();
        s3Client.putObject(request, RequestBody.fromBytes(content));
        return new StoredMediaObject(normalizedKey, null);
    }

    @Override
    public PresignedMediaUrl createPresignedGetUrl(String objectKey) {
        return createPresignedGetUrl(objectKey, Duration.ofSeconds(defaultPresignTtlSeconds));
    }

    @Override
    public PresignedMediaUrl createPresignedGetUrl(String objectKey, Duration ttl) {
        String normalizedKey = normalizeKey(objectKey);
        Duration effectiveTtl = (ttl != null && !ttl.isZero() && !ttl.isNegative())
                ? ttl
                : Duration.ofSeconds(defaultPresignTtlSeconds);

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(privateBucket)
                .key(normalizedKey)
                .build();
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(effectiveTtl)
                .getObjectRequest(getObjectRequest)
                .build();

        String presignedUrl = s3Presigner.presignGetObject(presignRequest).url().toString();
        return new PresignedMediaUrl(presignedUrl, effectiveTtl.getSeconds());
    }

    String normalizeKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw AppException.badRequest("objectKey không được rỗng");
        }
        String trimmed = objectKey.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.isEmpty()
                || trimmed.contains("..")
                || trimmed.contains("\\")
                || !SAFE_KEY_PATTERN.matcher(trimmed).matches()) {
            throw AppException.badRequest("objectKey chứa ký tự không hợp lệ");
        }
        return trimmed;
    }

    private String requireText(String value, String envName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("MEDIA_STORAGE_PROVIDER=s3 yêu cầu cấu hình " + envName);
        }
        return value.trim();
    }

    private String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
