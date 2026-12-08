package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MediaFileValidator — Magic bytes & size validation tests")
class MediaFileValidatorTest {

    private MediaFileValidator validator;

    @BeforeEach
    void setUp() {
        MediaProperties properties = new MediaProperties();
        properties.setMaxImageBytes(5L * 1024 * 1024);
        properties.setMaxAvatarBytes(2L * 1024 * 1024);
        properties.setMaxAudioBytes(10L * 1024 * 1024);
        validator = new MediaFileValidator(properties);
    }

    @Test
    @DisplayName("Accepts valid PNG, JPEG, WEBP for QUESTION_IMAGE")
    void validate_validImages_succeed() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};
        byte[] jpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
        byte[] webp = new byte[]{'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8'};

        var rPng = validator.validate(new MockMultipartFile("file", "q.png", "image/png", png), MediaCategory.QUESTION_IMAGE);
        var rJpg = validator.validate(new MockMultipartFile("file", "q.jpg", "image/jpeg", jpg), MediaCategory.QUESTION_IMAGE);
        var rWebp = validator.validate(new MockMultipartFile("file", "q.webp", "image/webp", webp), MediaCategory.AVATAR);

        assertThat(rPng.contentType()).isEqualTo("image/png");
        assertThat(rPng.extension()).isEqualTo("png");
        assertThat(rJpg.contentType()).isEqualTo("image/jpeg");
        assertThat(rJpg.extension()).isEqualTo("jpg");
        assertThat(rWebp.contentType()).isEqualTo("image/webp");
        assertThat(rWebp.extension()).isEqualTo("webp");
    }

    @Test
    @DisplayName("Accepts valid MP3 with 10-byte ID3v2 header or MPEG Layer III frame sync")
    void validate_validMp3_succeeds() {
        byte[] id3Mp3 = new byte[]{'I', 'D', '3', 0x03, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10};
        byte[] frameMp3 = new byte[]{(byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x64};

        var r1 = validator.validate(new MockMultipartFile("file", "part1.mp3", "audio/mpeg", id3Mp3), MediaCategory.EXAM_AUDIO);
        var r2 = validator.validate(new MockMultipartFile("file", "part2.mp3", "audio/mpeg", frameMp3), MediaCategory.EXAM_AUDIO);

        assertThat(r1.contentType()).isEqualTo("audio/mpeg");
        assertThat(r1.extension()).isEqualTo("mp3");
        assertThat(r2.contentType()).isEqualTo("audio/mpeg");
        assertThat(r2.extension()).isEqualTo("mp3");
    }

    @Test
    @DisplayName("Rejects truncated 2-byte MP3 sync, non-Layer-III frames, and reserved bitrate/samplerate headers")
    void validate_rejectsFakeMp3Headers() {
        byte[] twoBytes = new byte[]{(byte) 0xFF, (byte) 0xFB};
        byte[] layerOne = new byte[]{(byte) 0xFF, (byte) 0xFE, (byte) 0x90, 0x00};
        byte[] reservedBitrate = new byte[]{(byte) 0xFF, (byte) 0xFB, (byte) 0xFC, 0x00};

        for (byte[] bad : new byte[][]{twoBytes, layerOne, reservedBitrate}) {
            assertThatThrownBy(() -> validator.validate(
                    new MockMultipartFile("file", "bad.mp3", "audio/mpeg", bad), MediaCategory.EXAM_AUDIO))
                    .isInstanceOf(AppException.class)
                    .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_INVALID_FILE_TYPE"));
        }
    }

    @Test
    @DisplayName("Rejects spoofed HTML/SVG disguised as .png or .mp3")
    void validate_spoofedTypes_throwsBadRequest() {
        byte[] svgBytes = "<svg onload=alert(1)></svg>".getBytes(StandardCharsets.UTF_8);
        byte[] htmlBytes = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "evil.png", "image/png", svgBytes), MediaCategory.QUESTION_IMAGE))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_INVALID_FILE_TYPE"));

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "evil.mp3", "audio/mpeg", htmlBytes), MediaCategory.EXAM_AUDIO))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_INVALID_FILE_TYPE"));
    }

    @Test
    @DisplayName("Rejects category mismatch (MP3 uploaded as image or PNG uploaded as audio)")
    void validate_categoryMismatch_throwsBadRequest() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] mp3 = new byte[]{'I', 'D', '3', 0x03, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10};

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "track.mp3", "audio/mpeg", mp3), MediaCategory.QUESTION_IMAGE))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_INVALID_FILE_TYPE"));

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "img.png", "image/png", png), MediaCategory.EXAM_AUDIO))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("MEDIA_INVALID_FILE_TYPE"));
    }

    @Test
    @DisplayName("Rejects empty files and oversized image (>5MB) or audio (>10MB)")
    void validate_emptyAndOversized_throwsExpectedExceptions() {
        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "empty.png", "image/png", new byte[0]), MediaCategory.QUESTION_IMAGE))
                .isInstanceOf(AppException.class);

        byte[] largeImage = new byte[5 * 1024 * 1024 + 1];
        largeImage[0] = (byte) 0x89;
        largeImage[1] = 0x50;
        largeImage[2] = 0x4E;
        largeImage[3] = 0x47;
        largeImage[4] = 0x0D;
        largeImage[5] = 0x0A;
        largeImage[6] = 0x1A;
        largeImage[7] = 0x0A;

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "huge.png", "image/png", largeImage), MediaCategory.QUESTION_IMAGE))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appEx = (AppException) ex;
                    assertThat(appEx.getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
                    assertThat(appEx.getCode()).isEqualTo("MEDIA_FILE_TOO_LARGE");
                });

        byte[] largeAudio = new byte[10 * 1024 * 1024 + 1];
        largeAudio[0] = 'I';
        largeAudio[1] = 'D';
        largeAudio[2] = '3';

        assertThatThrownBy(() -> validator.validate(
                new MockMultipartFile("file", "huge.mp3", "audio/mpeg", largeAudio), MediaCategory.EXAM_AUDIO))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appEx = (AppException) ex;
                    assertThat(appEx.getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
                    assertThat(appEx.getCode()).isEqualTo("MEDIA_FILE_TOO_LARGE");
                });
    }
}
