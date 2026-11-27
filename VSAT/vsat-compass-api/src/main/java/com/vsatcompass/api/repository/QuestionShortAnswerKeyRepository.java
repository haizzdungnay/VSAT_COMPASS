package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.QuestionShortAnswerKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionShortAnswerKeyRepository extends JpaRepository<QuestionShortAnswerKey, Long> {
}
