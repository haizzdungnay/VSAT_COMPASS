package com.vsatcompass.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

@Entity
@Table(
        name = "exam_variant_questions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"variant_id", "question_order"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamVariantQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "exam_question_id", nullable = false)
    private Long examQuestionId;

    @Column(name = "question_order", nullable = false)
    private Integer questionOrder;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "option_order", columnDefinition = "jsonb")
    private List<Long> optionOrder;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "subitem_order", columnDefinition = "jsonb")
    private List<String> subitemOrder;
}
