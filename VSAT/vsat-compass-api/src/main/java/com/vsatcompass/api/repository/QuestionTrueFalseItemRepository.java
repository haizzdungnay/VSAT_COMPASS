package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionTrueFalseItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuestionTrueFalseItemRepository extends JpaRepository<QuestionTrueFalseItem, Long> {

    List<QuestionTrueFalseItem> findByQuestionIdOrderByDisplayOrderAsc(Long questionId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM QuestionTrueFalseItem t WHERE t.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
