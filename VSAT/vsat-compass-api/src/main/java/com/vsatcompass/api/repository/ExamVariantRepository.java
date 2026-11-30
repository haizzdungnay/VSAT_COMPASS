package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExamVariantRepository extends JpaRepository<ExamVariant, Long> {

    List<ExamVariant> findByExamIdOrderByVariantCodeAsc(Long examId);

    void deleteByExamId(Long examId);

    long countByExamId(Long examId);
}
