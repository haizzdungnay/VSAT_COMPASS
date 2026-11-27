package com.vsatcompass.api.entity;

import com.vsatcompass.api.entity.enums.ShortAnswerValueType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Entity
@Table(name = "question_short_answer_keys")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionShortAnswerKey {

    @Id
    @Column(name = "question_id")
    private Long questionId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "value_type", nullable = false, columnDefinition = "short_answer_value_type")
    private ShortAnswerValueType valueType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accepted_answers", nullable = false, columnDefinition = "jsonb")
    private List<String> acceptedAnswers;

    @Column(name = "numeric_value", precision = 20, scale = 8)
    private BigDecimal numericValue;

    @Column(name = "numeric_tolerance", precision = 20, scale = 8)
    private BigDecimal numericTolerance;

    @Column(name = "unit", length = 50)
    private String unit;

    @Builder.Default
    @Column(name = "case_sensitive", nullable = false)
    private boolean caseSensitive = false;

    @Builder.Default
    @Column(name = "trim_whitespace", nullable = false)
    private boolean trimWhitespace = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static QuestionShortAnswerKey fromAnswerText(Long questionId, String rawAnswer) {
        String trimmed = rawAnswer == null ? "" : rawAnswer.trim();
        String normalizedNumeric = trimmed.replace(',', '.');
        try {
            if (!normalizedNumeric.isEmpty()) {
                BigDecimal numericVal = new BigDecimal(normalizedNumeric);
                return QuestionShortAnswerKey.builder()
                        .questionId(questionId)
                        .valueType(ShortAnswerValueType.NUMERIC)
                        .acceptedAnswers(List.of(trimmed))
                        .numericValue(numericVal)
                        .numericTolerance(BigDecimal.ZERO)
                        .caseSensitive(false)
                        .trimWhitespace(true)
                        .build();
            }
        } catch (NumberFormatException ignored) {
            // Fall through to TEXT
        }
        return QuestionShortAnswerKey.builder()
                .questionId(questionId)
                .valueType(ShortAnswerValueType.TEXT)
                .acceptedAnswers(trimmed.isEmpty() ? List.of() : List.of(trimmed))
                .numericValue(null)
                .numericTolerance(null)
                .caseSensitive(false)
                .trimWhitespace(true)
                .build();
    }
}
