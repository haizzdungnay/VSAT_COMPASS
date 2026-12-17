package com.vsatcompass.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiExplainRequest {

    @NotNull
    private Long questionId;

    private Long selectedOptionId;

    @Size(max = 32)
    private String mode;

    @Size(max = 600)
    private String studentAnswerSummary;

    public AiExplainRequest(Long questionId, Long selectedOptionId) {
        this(questionId, selectedOptionId, null, null);
    }
}
