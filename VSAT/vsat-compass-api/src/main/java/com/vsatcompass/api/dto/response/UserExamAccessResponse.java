package com.vsatcompass.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserExamAccessResponse {

    private Long id;
    private Long userId;
    private Long examId;
    private String examCode;
    private String examTitle;
    private Long packageId;
    private Long transactionId;
    private Long grantedBy;
    private OffsetDateTime grantedAt;
    private OffsetDateTime expiresAt;
    private Integer maxAttempts;
    private Integer usedAttempts;
    private OffsetDateTime revokedAt;
    private boolean active;
}
