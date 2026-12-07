package com.vsatcompass.api.repository;

import com.vsatcompass.api.entity.PackageExam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PackageExamRepository extends JpaRepository<PackageExam, Long> {

    List<PackageExam> findByPackageId(Long packageId);

    List<PackageExam> findByPackageIdIn(Collection<Long> packageIds);

    List<PackageExam> findByExamId(Long examId);

    void deleteByPackageId(Long packageId);

    boolean existsByPackageIdAndExamId(Long packageId, Long examId);
}
