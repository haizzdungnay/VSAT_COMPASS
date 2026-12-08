package com.vsatcompass.api.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MediaUploadResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private String objectKey;
    private String url;
    private String previewUrl;
    private String visibility;
    private String category;
    private String contentType;
    private long sizeBytes;
    private Long expiresInSeconds;
}
