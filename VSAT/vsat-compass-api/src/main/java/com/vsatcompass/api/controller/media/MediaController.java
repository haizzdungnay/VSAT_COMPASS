package com.vsatcompass.api.controller.media;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.response.MediaUploadResponse;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.MediaUploadService;
import com.vsatcompass.api.service.media.LocalMediaStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
@Tag(name = "Media Storage", description = "Upload media to Object Storage (R2/S3/Local) & serve protected audio")
public class MediaController {

    private final MediaUploadService mediaUploadService;

    @Autowired(required = false)
    private LocalMediaStorageService localMediaStorageService;

    @PostMapping("/admin/media/upload")
    @PreAuthorize("hasAnyRole('CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "MEDIA-1: Admin upload ảnh câu hỏi hoặc audio bài nghe")
    public ResponseEntity<ApiResponse<MediaUploadResponse>> adminUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", defaultValue = "QUESTION_IMAGE") String category) {
        MediaUploadResponse response = mediaUploadService.upload(file, category);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Tải tệp media lên thành công"));
    }

    @PostMapping("/collaborator/media/upload")
    @PreAuthorize("hasAnyRole('COLLABORATOR', 'CONTENT_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "MEDIA-1: Collaborator upload ảnh câu hỏi hoặc audio bài nghe")
    public ResponseEntity<ApiResponse<MediaUploadResponse>> collaboratorUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", defaultValue = "QUESTION_IMAGE") String category) {
        MediaUploadResponse response = mediaUploadService.upload(file, category);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Tải tệp media lên thành công"));
    }

    @GetMapping("/media/public/**")
    @Operation(summary = "MEDIA-1: Phục vụ tệp ảnh công khai khi chạy local storage provider")
    public ResponseEntity<Resource> servePublic(HttpServletRequest request) {
        if (localMediaStorageService == null) {
            throw AppException.notFound("MediaFile", "public");
        }
        String servletPath = request.getServletPath();
        String prefix = "/media/public/";
        int idx = servletPath.indexOf(prefix);
        if (idx < 0 || idx + prefix.length() >= servletPath.length()) {
            throw AppException.notFound("MediaFile", "");
        }
        String objectKey = servletPath.substring(idx + prefix.length());
        Path filePath = localMediaStorageService.resolvePublicFile(objectKey);

        MediaType mediaType = resolveSafeMediaType(objectKey);
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(filePath));
    }

    @GetMapping("/media/stream")
    @Operation(summary = "MEDIA-1: Stream audio bài nghe qua chữ ký HMAC ngắn hạn khi chạy local storage provider")
    public ResponseEntity<Resource> streamProtectedAudio(
            @RequestParam("key") String key,
            @RequestParam("exp") long exp,
            @RequestParam("sig") String sig) {
        if (localMediaStorageService == null) {
            throw AppException.notFound("MediaFile", key);
        }
        Path filePath = localMediaStorageService.resolveVerifiedPrivateFile(key, exp, sig);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("audio/mpeg"))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(filePath));
    }

    private MediaType resolveSafeMediaType(String objectKey) {
        String lower = objectKey.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lower.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        if (lower.endsWith(".mp3")) {
            return MediaType.parseMediaType("audio/mpeg");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
