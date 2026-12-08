package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.MediaUploadResponse;
import com.vsatcompass.api.service.MediaUploadService;
import com.vsatcompass.api.service.media.MediaCategory;
import com.vsatcompass.api.service.media.MediaFileValidator;
import com.vsatcompass.api.service.media.MediaStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MediaUploadServiceImpl implements MediaUploadService {

    private final MediaFileValidator mediaFileValidator;
    private final MediaStorageService mediaStorageService;

    @Override
    public MediaUploadResponse upload(MultipartFile file, String rawCategory) {
        MediaCategory category = MediaCategory.fromString(rawCategory);
        MediaFileValidator.ValidatedMediaFile validated = mediaFileValidator.validate(file, category);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String objectKey = String.format("%s/%04d/%02d/%s.%s",
                category.getKeyPrefix(),
                today.getYear(),
                today.getMonthValue(),
                UUID.randomUUID(),
                validated.extension());

        if (category.isPublicAsset()) {
            MediaStorageService.StoredMediaObject stored = mediaStorageService.uploadPublic(
                    objectKey, validated.content(), validated.contentType());
            return MediaUploadResponse.builder()
                    .objectKey(stored.objectKey())
                    .url(stored.publicUrl())
                    .previewUrl(stored.publicUrl())
                    .visibility("PUBLIC")
                    .category(category.name())
                    .contentType(validated.contentType())
                    .sizeBytes(validated.sizeBytes())
                    .build();
        }

        MediaStorageService.StoredMediaObject stored = mediaStorageService.uploadPrivate(
                objectKey, validated.content(), validated.contentType());
        MediaStorageService.PresignedMediaUrl presigned = mediaStorageService.createPresignedGetUrl(stored.objectKey());

        return MediaUploadResponse.builder()
                .objectKey(stored.objectKey())
                .url(null)
                .previewUrl(presigned.url())
                .visibility("PRIVATE")
                .category(category.name())
                .contentType(validated.contentType())
                .sizeBytes(validated.sizeBytes())
                .expiresInSeconds(presigned.expiresInSeconds())
                .build();
    }
}
