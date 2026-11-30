package com.vsatcompass.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminSessionSummaryResponse {
    private Long id;
    private Long examId;
    private String examCode;
    private String examTitle;
    private Long examWindowId;
    private String windowCode;
    private String windowTitle;
    private Long userId;
    private String studentName;
    private String studentEmail;
    private String mode;
    private String status;
    private String variantCode;
    private BigDecimal rawScore;
    private BigDecimal maxRawScore;
    private BigDecimal scorePercentage;
    private Integer correctCount;
    private Integer totalQuestions;
    private Integer answeredCount;
    private Integer violationCount;
    private Boolean autoSubmittedByProctoring;
    private Integer timeSpentSeconds;
    private OffsetDateTime startedAt;
    private OffsetDateTime submittedAt;
}
