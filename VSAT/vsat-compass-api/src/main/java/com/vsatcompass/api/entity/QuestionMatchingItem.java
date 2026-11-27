package com.vsatcompass.api.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "question_matching_items",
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
public class QuestionMatchingItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "item_key", nullable = false, length = 10)
    private String itemKey;

    @Column(name = "item_text", nullable = false, columnDefinition = "TEXT")
    private String itemText;

    @Column(name = "item_html", columnDefinition = "TEXT")
    private String itemHtml;

    @Column(name = "correct_choice_key", nullable = false, length = 10)
    private String correctChoiceKey;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
