package com.vsatcompass.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "question_true_false_items",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"question_id", "item_key"}),
                @UniqueConstraint(columnNames = {"question_id", "display_order"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionTrueFalseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "item_key", nullable = false, length = 5)
    private String itemKey;

    @Column(name = "statement_text", nullable = false, columnDefinition = "TEXT")
    private String statementText;

    @Column(name = "statement_html", columnDefinition = "TEXT")
    private String statementHtml;

    @Column(name = "is_correct", nullable = false)
    private Boolean isCorrect;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
