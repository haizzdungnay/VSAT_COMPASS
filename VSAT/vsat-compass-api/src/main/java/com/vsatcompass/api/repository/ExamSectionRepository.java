package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamSection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExamSectionRepository extends JpaRepository<ExamSection, Long> {

    List<ExamSection> findByExamIdOrderBySectionOrderAsc(Long examId);

    void deleteByExamId(Long examId);
}
