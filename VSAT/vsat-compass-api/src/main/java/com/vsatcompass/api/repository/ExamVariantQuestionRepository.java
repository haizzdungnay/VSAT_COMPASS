package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamVariantQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamVariantQuestionRepository extends JpaRepository<ExamVariantQuestion, Long> {

    List<ExamVariantQuestion> findByVariantIdOrderByQuestionOrderAsc(Long variantId);

    Optional<ExamVariantQuestion> findByVariantIdAndExamQuestionId(Long variantId, Long examQuestionId);

    long countByVariantId(Long variantId);

    @Query("SELECT vq.variantId AS variantId, COUNT(vq) AS count FROM ExamVariantQuestion vq WHERE vq.variantId IN :variantIds GROUP BY vq.variantId")
    List<VariantQuestionCount> countByVariantIds(@Param("variantIds") Collection<Long> variantIds);

    interface VariantQuestionCount {
        Long getVariantId();
        Long getCount();
    }
}
