package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionMatchingChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface QuestionMatchingChoiceRepository extends JpaRepository<QuestionMatchingChoice, Long> {

    List<QuestionMatchingChoice> findByQuestionIdOrderByDisplayOrderAsc(Long questionId);

    List<QuestionMatchingChoice> findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(Collection<Long> questionIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM QuestionMatchingChoice c WHERE c.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
