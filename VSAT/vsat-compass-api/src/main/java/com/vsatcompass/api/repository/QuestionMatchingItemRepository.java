package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionMatchingItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuestionMatchingItemRepository extends JpaRepository<QuestionMatchingItem, Long> {

    List<QuestionMatchingItem> findByQuestionIdOrderByDisplayOrderAsc(Long questionId);

    void deleteByQuestionId(Long questionId);
}
