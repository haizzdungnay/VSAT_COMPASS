package com.vsatcompass.api.entity;

import com.vsatcompass.api.entity.enums.QuestionType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(
        name = "exam_sections",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"exam_id", "section_order"}),
                @UniqueConstraint(columnNames = {"exam_id", "question_type"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "question_type", nullable = false, columnDefinition = "question_type")
    private QuestionType questionType;

    @Column(name = "section_order", nullable = false)
    private Integer sectionOrder;

    @Column(name = "section_title", length = 200)
    private String sectionTitle;

    @Column(name = "required_question_count", nullable = false)
    private Integer requiredQuestionCount;

    @Column(name = "max_raw_score", nullable = false, precision = 7, scale = 2)
    private BigDecimal maxRawScore;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
