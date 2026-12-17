package com.vsatcompass.api.controller.media;

import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.security.service.CustomUserDetailsService;
import com.vsatcompass.api.service.MediaUploadService;
import com.vsatcompass.api.service.media.LocalMediaStorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MediaController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("MediaController — Protected audio HTTP Range 200/206/416/403 & public serving")
class MediaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MediaUploadService mediaUploadService;

    @MockitoBean
    private LocalMediaStorageService localMediaStorageService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @TempDir
    Path tempDir;

    private byte[] createAudioBytes(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) (i % 251);
        }
        return data;
    }

    @Test
    @DisplayName("Full stream without Range returns 200 with no-store and Accept-Ranges")
    void streamFullAudio_returns200() throws Exception {
        byte[] audio = createAudioBytes(512);
        Path audioFile = tempDir.resolve("sample.mp3");
        Files.write(audioFile, audio);
        when(localMediaStorageService.resolveVerifiedPrivateFile("audio/sample.mp3", 9999999999L, "valid"))
                .thenReturn(audioFile);

        mockMvc.perform(get("/media/stream")
                        .param("key", "audio/sample.mp3")
                        .param("exp", "9999999999")
                        .param("sig", "valid"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(audio));
    }

    @Test
    @DisplayName("Range bytes=0-99 returns 206 Partial Content across Accept */*, audio/mpeg, and application/json")
    void streamRangePrefix_returns206AcrossAcceptHeaders() throws Exception {
        byte[] audio = createAudioBytes(512);
        Path audioFile = tempDir.resolve("range.mp3");
        Files.write(audioFile, audio);
        when(localMediaStorageService.resolveVerifiedPrivateFile("audio/range.mp3", 9999999999L, "valid"))
                .thenReturn(audioFile);

        byte[] expectedSlice = Arrays.copyOfRange(audio, 0, 100);
        for (String accept : new String[]{"*/*", "audio/mpeg", "application/json"}) {
            mockMvc.perform(get("/media/stream")
                            .param("key", "audio/range.mp3")
                            .param("exp", "9999999999")
                            .param("sig", "valid")
                            .header(HttpHeaders.RANGE, "bytes=0-99")
                            .header(HttpHeaders.ACCEPT, accept))
                    .andExpect(status().isPartialContent())
                    .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "audio/mpeg"))
                    .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-99/512"))
                    .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, 100L))
                    .andExpect(content().bytes(expectedSlice));
        }
    }

    @Test
    @DisplayName("Suffix and open-ended Ranges return exact 206 slices")
    void streamSuffixAndOpenRange_returns206() throws Exception {
        byte[] audio = createAudioBytes(512);
        Path audioFile = tempDir.resolve("suffix.mp3");
        Files.write(audioFile, audio);
        when(localMediaStorageService.resolveVerifiedPrivateFile("audio/suffix.mp3", 9999999999L, "valid"))
                .thenReturn(audioFile);

        mockMvc.perform(get("/media/stream")
                        .param("key", "audio/suffix.mp3")
                        .param("exp", "9999999999")
                        .param("sig", "valid")
                        .header(HttpHeaders.RANGE, "bytes=-100"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 412-511/512"))
                .andExpect(content().bytes(Arrays.copyOfRange(audio, 412, 512)));

        mockMvc.perform(get("/media/stream")
                        .param("key", "audio/suffix.mp3")
                        .param("exp", "9999999999")
                        .param("sig", "valid")
                        .header(HttpHeaders.RANGE, "bytes=400-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 400-511/512"))
                .andExpect(content().bytes(Arrays.copyOfRange(audio, 400, 512)));
    }

    @Test
    @DisplayName("Out-of-bounds and malformed Range headers return 416")
    void streamInvalidRanges_return416() throws Exception {
        byte[] audio = createAudioBytes(512);
        Path audioFile = tempDir.resolve("bad-range.mp3");
        Files.write(audioFile, audio);
        when(localMediaStorageService.resolveVerifiedPrivateFile("audio/bad.mp3", 9999999999L, "valid"))
                .thenReturn(audioFile);

        for (String badRange : new String[]{"bytes=9999-", "bytes=abc-def", "bytes=100-50"}) {
            mockMvc.perform(get("/media/stream")
                            .param("key", "audio/bad.mp3")
                            .param("exp", "9999999999")
                            .param("sig", "valid")
                            .header(HttpHeaders.RANGE, badRange)
                            .header(HttpHeaders.ACCEPT, "audio/mpeg"))
                    .andExpect(status().isRequestedRangeNotSatisfiable())
                    .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes */512"));
        }
    }

    @Test
    @DisplayName("Invalid signature returns 403 and public image returns 200 with nosniff")
    void streamForbiddenAndPublicServe() throws Exception {
        when(localMediaStorageService.resolveVerifiedPrivateFile("audio/x.mp3", 999L, "bad"))
                .thenThrow(AppException.forbidden("Invalid signature"));

        mockMvc.perform(get("/media/stream")
                        .param("key", "audio/x.mp3")
                        .param("exp", "999")
                        .param("sig", "bad"))
                .andExpect(status().isForbidden());

        Path png = tempDir.resolve("img.png");
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        Files.write(png, pngBytes);
        when(localMediaStorageService.resolvePublicFile("img/img.png")).thenReturn(png);

        mockMvc.perform(get("/media/public/img/img.png").servletPath("/media/public/img/img.png"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(pngBytes));
    }
}
