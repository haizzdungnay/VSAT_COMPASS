package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class MediaFileValidator {

    private final MediaProperties mediaProperties;

    public ValidatedMediaFile validate(MultipartFile file, MediaCategory category) {
        if (file == null || file.isEmpty()) {
            throw AppException.badRequest("Tệp tải lên không được rỗng");
        }

        long maxBytes = maxBytesFor(category);
        if (file.getSize() > maxBytes) {
            throw new AppException(HttpStatus.PAYLOAD_TOO_LARGE, "MEDIA_FILE_TOO_LARGE",
                    "Kích thước tệp vượt quá giới hạn cho phép (" + formatLimit(maxBytes) + ")");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw AppException.badRequest("Không thể đọc dữ liệu tệp tải lên");
        }

        if (content.length == 0) {
            throw AppException.badRequest("Tệp tải lên không được rỗng");
        }
        if (content.length > maxBytes) {
            throw new AppException(HttpStatus.PAYLOAD_TOO_LARGE, "MEDIA_FILE_TOO_LARGE",
                    "Kích thước tệp vượt quá giới hạn cho phép (" + formatLimit(maxBytes) + ")");
        }

        DetectedType detected = detectMagicType(content);
        if (detected == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_INVALID_FILE_TYPE",
                    allowedMessageFor(category));
        }

        boolean matchesCategory = switch (category) {
            case QUESTION_IMAGE, AVATAR -> detected.contentType().startsWith("image/");
            case EXAM_AUDIO -> "audio/mpeg".equals(detected.contentType());
        };

        if (!matchesCategory) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_INVALID_FILE_TYPE",
                    allowedMessageFor(category));
        }

        return new ValidatedMediaFile(detected.contentType(), detected.extension(), content.length, content);
    }

    private long maxBytesFor(MediaCategory category) {
        return switch (category) {
            case QUESTION_IMAGE -> mediaProperties.getMaxImageBytes();
            case AVATAR -> mediaProperties.getMaxAvatarBytes();
            case EXAM_AUDIO -> mediaProperties.getMaxAudioBytes();
        };
    }

    private String allowedMessageFor(MediaCategory category) {
        return switch (category) {
            case QUESTION_IMAGE, AVATAR -> "Định dạng ảnh không hợp lệ. Chỉ hỗ trợ PNG, JPEG, WEBP";
            case EXAM_AUDIO -> "Định dạng âm thanh không hợp lệ. Chỉ hỗ trợ tệp MP3 (audio/mpeg)";
        };
    }

    private String formatLimit(long maxBytes) {
        if (maxBytes >= 1024 * 1024) {
            return (maxBytes / (1024 * 1024)) + "MB";
        }
        return maxBytes + " bytes";
    }

    private DetectedType detectMagicType(byte[] b) {
        if (isPng(b)) {
            return new DetectedType("image/png", "png");
        }
        if (isJpeg(b)) {
            return new DetectedType("image/jpeg", "jpg");
        }
        if (isWebp(b)) {
            return new DetectedType("image/webp", "webp");
        }
        if (isMp3(b)) {
            return new DetectedType("audio/mpeg", "mp3");
        }
        return null;
    }

    private boolean isPng(byte[] b) {
        return b.length >= 8
                && (b[0] & 0xFF) == 0x89
                && b[1] == 0x50
                && b[2] == 0x4E
                && b[3] == 0x47
                && b[4] == 0x0D
                && b[5] == 0x0A
                && b[6] == 0x1A
                && b[7] == 0x0A;
    }

    private boolean isJpeg(byte[] b) {
        return b.length >= 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isWebp(byte[] b) {
        return b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private boolean isMp3(byte[] b) {
        if (b.length >= 10
                && b[0] == 'I'
                && b[1] == 'D'
                && b[2] == '3'
                && (b[3] & 0xFF) < 0xFF
                && (b[4] & 0xFF) < 0xFF
                && (b[6] & 0x80) == 0
                && (b[7] & 0x80) == 0
                && (b[8] & 0x80) == 0
                && (b[9] & 0x80) == 0) {
            return true;
        }
        return b.length >= 3
                && b[0] == (byte) 0xFF
                && (b[1] & 0xE0) == 0xE0
                && (b[1] & 0x18) != 0x08
                && (b[1] & 0x06) == 0x02
                && (b[2] & 0xF0) != 0xF0
                && (b[2] & 0x0C) != 0x0C;
    }

    private record DetectedType(String contentType, String extension) {}

    public record ValidatedMediaFile(String contentType, String extension, long sizeBytes, byte[] content) {}
}
