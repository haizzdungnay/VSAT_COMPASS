package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ScoringProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ScoringProfileRepository extends JpaRepository<ScoringProfile, Long> {

    List<ScoringProfile> findByIsActiveTrueOrderByIdAsc();

    Optional<ScoringProfile> findByCode(String code);
}
