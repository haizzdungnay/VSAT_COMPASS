package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.MediaUploadResponse;
import org.springframework.web.multipart.MultipartFile;

public interface MediaUploadService {

    MediaUploadResponse upload(MultipartFile file, String category);
}
