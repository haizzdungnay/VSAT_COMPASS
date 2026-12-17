package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.controller.media.MediaController;
import com.vsatcompass.api.dto.response.MediaUploadResponse;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.MediaUploadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MediaHardening — P1-6 avatar endpoint & S3 key sanitization")
class MediaHardeningTest {

    @Test
    @DisplayName("POST /media/avatar is accessible to any authenticated user and forces category AVATAR")
    void mediaController_uploadAvatar_forcesAvatarCategoryAndAllowsAuthenticated() throws NoSuchMethodException {
        Method uploadAvatar = MediaController.class.getMethod("uploadAvatar", org.springframework.web.multipart.MultipartFile.class);
        PreAuthorize preAuth = uploadAvatar.getAnnotation(PreAuthorize.class);
        assertThat(preAuth).isNotNull();
        assertThat(preAuth.value()).isEqualTo("isAuthenticated()");

        MediaUploadService uploadService = mock(MediaUploadService.class);
        MediaController controller = new MediaController(uploadService);
        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", new byte[]{1, 2, 3});
        MediaUploadResponse expected = MediaUploadResponse.builder()
                .objectKey("images/avatars/2026/12/me.png")
                .url("/api/v1/media/public/images/avatars/2026/12/me.png")
                .category("AVATAR")
                .build();
        when(uploadService.upload(file, "AVATAR")).thenReturn(expected);

        var response = controller.uploadAvatar(file);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData().getCategory()).isEqualTo("AVATAR");
        verify(uploadService).upload(file, "AVATAR");
    }

    @Test
    @DisplayName("S3MediaStorageService rejects traversal, backslash, leading/blank keys before contacting S3")
    void s3MediaStorageService_rejectsUnsafeKeys() {
        S3MediaStorageService s3 = new S3MediaStorageService(new MediaProperties());

        for (String badKey : new String[]{"", "   ", "../secret.png", "images/../../etc/passwd", "images\\evil.png", "images/a b.png"}) {
            assertThatThrownBy(() -> s3.uploadPublic(badKey, new byte[]{1}, "image/png"))
                    .as("Expected rejection for key: " + badKey)
                    .isInstanceOfSatisfying(AppException.class,
                            ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
    }
}
