package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.ExamPackage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExamPackageRepository extends JpaRepository<ExamPackage, Long> {

    Optional<ExamPackage> findByCode(String code);

    boolean existsByCode(String code);

    List<ExamPackage> findByIsActiveTrueOrderByPriceAscIdAsc();

    Optional<ExamPackage> findByIdAndIsActiveTrue(Long id);

    Page<ExamPackage> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
