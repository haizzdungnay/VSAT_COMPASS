package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionMatchingItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface QuestionMatchingItemRepository extends JpaRepository<QuestionMatchingItem, Long> {

    List<QuestionMatchingItem> findByQuestionIdOrderByDisplayOrderAsc(Long questionId);

    List<QuestionMatchingItem> findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(Collection<Long> questionIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM QuestionMatchingItem i WHERE i.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
