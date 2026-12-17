package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface QuestionOptionRepository extends JpaRepository<QuestionOption, Long> {

    List<QuestionOption> findByQuestionIdOrderByDisplayOrderAscIdAsc(Long questionId);

    List<QuestionOption> findByQuestionIdInOrderByQuestionIdAscDisplayOrderAscIdAsc(Collection<Long> questionIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM QuestionOption o WHERE o.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
