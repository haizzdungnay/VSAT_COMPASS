package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamVariantQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExamVariantQuestionRepository extends JpaRepository<ExamVariantQuestion, Long> {

    List<ExamVariantQuestion> findByVariantIdOrderByQuestionOrderAsc(Long variantId);

    Optional<ExamVariantQuestion> findByVariantIdAndExamQuestionId(Long variantId, Long examQuestionId);

    long countByVariantId(Long variantId);
}
