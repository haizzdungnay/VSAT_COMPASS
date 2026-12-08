package com.vsatcompass.api.service.media;

import java.time.Duration;

public interface MediaStorageService {

    StoredMediaObject uploadPublic(String objectKey, byte[] content, String contentType);

    StoredMediaObject uploadPrivate(String objectKey, byte[] content, String contentType);

    PresignedMediaUrl createPresignedGetUrl(String objectKey, Duration ttl);

    default PresignedMediaUrl createPresignedGetUrl(String objectKey) {
        return createPresignedGetUrl(objectKey, Duration.ofSeconds(180));
    }

    record StoredMediaObject(String objectKey, String publicUrl) {}

    record PresignedMediaUrl(String url, long expiresInSeconds) {}
}
