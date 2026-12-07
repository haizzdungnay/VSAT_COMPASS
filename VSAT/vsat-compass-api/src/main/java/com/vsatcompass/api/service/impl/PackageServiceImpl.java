package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.dto.response.PackageSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.SubjectRepository;
import com.vsatcompass.api.service.PackageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PackageServiceImpl implements PackageService {

    private final ExamPackageRepository examPackageRepository;
    private final PackageExamRepository packageExamRepository;
    private final ExamRepository examRepository;
    private final SubjectRepository subjectRepository;

    @Override
    public List<PackageSummaryResponse> listActivePackages() {
        List<ExamPackage> packages = examPackageRepository.findByIsActiveTrueOrderByPriceAscIdAsc();
        Map<Long, Integer> counts = countExamsByPackage(packages);
        return packages.stream()
                .map(pkg -> toSummary(pkg, counts.getOrDefault(pkg.getId(), pkg.getExamCount() != null ? pkg.getExamCount() : 0)))
                .toList();
    }

    @Override
    public PackageDetailResponse getActivePackage(Long id) {
        ExamPackage pkg = examPackageRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> AppException.notFound("ExamPackage", id));
        return toDetail(pkg);
    }

    @Override
    public Page<PackageSummaryResponse> listAdminPackages(Pageable pageable) {
        Page<ExamPackage> page = examPackageRepository.findAllByOrderByCreatedAtDesc(pageable);
        Map<Long, Integer> counts = countExamsByPackage(page.getContent());
        return page.map(pkg -> toSummary(pkg, counts.getOrDefault(pkg.getId(), pkg.getExamCount() != null ? pkg.getExamCount() : 0)));
    }

    @Override
    public PackageDetailResponse getAdminPackage(Long id) {
        ExamPackage pkg = loadPackage(id);
        return toDetail(pkg);
    }

    @Override
    @Transactional
    public PackageDetailResponse createPackage(AdminPackageCreateRequest req) {
        String code = req.getCode().trim();
        if (examPackageRepository.existsByCode(code)) {
            throw AppException.conflict("Package code already exists: " + code);
        }

        validatePrices(req.getPrice(), req.getOriginalPrice());
        validateSubjectIfPresent(req.getSubjectId());

        List<Long> distinctExamIds = deduplicateIds(req.getExamIds());
        validateAllExamsExist(distinctExamIds);

        ExamPackage pkg = ExamPackage.builder()
                .code(code)
                .name(req.getName().trim())
                .description(req.getDescription())
                .packageType(req.getPackageType())
                .subjectId(req.getSubjectId())
                .price(req.getPrice())
                .originalPrice(req.getOriginalPrice())
                .examCount(distinctExamIds.size())
                .durationDays(req.getDurationDays())
                .aiDailyQuota(req.getAiDailyQuota())
                .isActive(req.getIsActive() != null ? req.getIsActive() : Boolean.TRUE)
                .build();

        ExamPackage saved = examPackageRepository.save(pkg);
        savePackageExams(saved.getId(), distinctExamIds);

        log.info("Admin package created id={} code={} examCount={}",
                saved.getId(), saved.getCode(), distinctExamIds.size());
        return toDetail(saved);
    }

    @Override
    @Transactional
    public PackageDetailResponse updatePackage(Long id, AdminPackageUpdateRequest req) {
        ExamPackage pkg = loadPackage(id);

        BigDecimal effectivePrice = req.getPrice() != null ? req.getPrice() : pkg.getPrice();
        BigDecimal effectiveOriginal = req.getOriginalPrice() != null ? req.getOriginalPrice() : pkg.getOriginalPrice();
        validatePrices(effectivePrice, effectiveOriginal);

        if (req.getSubjectId() != null) {
            validateSubjectIfPresent(req.getSubjectId());
            pkg.setSubjectId(req.getSubjectId());
        }
        if (req.getName() != null && !req.getName().isBlank()) {
            pkg.setName(req.getName().trim());
        }
        if (req.getDescription() != null) {
            pkg.setDescription(req.getDescription());
        }
        if (req.getPackageType() != null) {
            pkg.setPackageType(req.getPackageType());
        }
        if (req.getPrice() != null) {
            pkg.setPrice(req.getPrice());
        }
        if (req.getOriginalPrice() != null) {
            pkg.setOriginalPrice(req.getOriginalPrice());
        }
        if (req.getDurationDays() != null) {
            pkg.setDurationDays(req.getDurationDays());
        }
        if (req.getAiDailyQuota() != null) {
            pkg.setAiDailyQuota(req.getAiDailyQuota());
        }
        if (req.getIsActive() != null) {
            pkg.setIsActive(req.getIsActive());
        }

        if (req.getExamIds() != null) {
            List<Long> distinctExamIds = deduplicateIds(req.getExamIds());
            validateAllExamsExist(distinctExamIds);
            packageExamRepository.deleteByPackageId(pkg.getId());
            packageExamRepository.flush();
            savePackageExams(pkg.getId(), distinctExamIds);
            pkg.setExamCount(distinctExamIds.size());
        }

        ExamPackage saved = examPackageRepository.save(pkg);
        log.info("Admin package updated id={} code={}", saved.getId(), saved.getCode());
        return toDetail(saved);
    }

    @Override
    @Transactional
    public PackageDetailResponse setPackageActive(Long id, boolean active) {
        ExamPackage pkg = loadPackage(id);
        pkg.setIsActive(active);
        ExamPackage saved = examPackageRepository.save(pkg);
        log.info("Admin package {} active={}", id, active);
        return toDetail(saved);
    }

    private ExamPackage loadPackage(Long id) {
        return examPackageRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("ExamPackage", id));
    }

    private void validatePrices(BigDecimal price, BigDecimal originalPrice) {
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw AppException.validationFailed("Package price must be >= 0");
        }
        if (price.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
            throw AppException.validationFailed("Package VND price must be an integer without decimals");
        }
        if (originalPrice != null && originalPrice.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
            throw AppException.validationFailed("Package originalPrice must be an integer without decimals");
        }
        if (originalPrice != null && originalPrice.compareTo(price) < 0) {
            throw AppException.validationFailed("originalPrice must be >= price");
        }
    }

    private void validateSubjectIfPresent(Long subjectId) {
        if (subjectId != null && !subjectRepository.existsById(subjectId)) {
            throw AppException.notFound("Subject", subjectId);
        }
    }

    private List<Long> deduplicateIds(List<Long> examIds) {
        if (examIds == null || examIds.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> set = new LinkedHashSet<>();
        for (Long id : examIds) {
            if (id != null) {
                set.add(id);
            }
        }
        return List.copyOf(set);
    }

    private void validateAllExamsExist(List<Long> examIds) {
        if (examIds.isEmpty()) {
            return;
        }
        List<Exam> found = examRepository.findAllById(examIds);
        if (found.size() != examIds.size()) {
            Set<Long> foundIds = found.stream().map(Exam::getId).collect(Collectors.toSet());
            Long missingId = examIds.stream().filter(id -> !foundIds.contains(id)).findFirst().orElse(null);
            throw AppException.notFound("Exam", missingId);
        }
    }

    private void savePackageExams(Long packageId, List<Long> examIds) {
        if (examIds.isEmpty()) {
            return;
        }
        List<PackageExam> rows = examIds.stream()
                .map(examId -> PackageExam.builder().packageId(packageId).examId(examId).build())
                .toList();
        packageExamRepository.saveAll(rows);
    }

    private Map<Long, Integer> countExamsByPackage(List<ExamPackage> packages) {
        if (packages.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = packages.stream().map(ExamPackage::getId).toList();
        List<PackageExam> rows = packageExamRepository.findByPackageIdIn(ids);
        return rows.stream()
                .collect(Collectors.groupingBy(PackageExam::getPackageId, Collectors.collectingAndThen(Collectors.counting(), Long::intValue)));
    }

    private PackageSummaryResponse toSummary(ExamPackage pkg, int examCount) {
        return PackageSummaryResponse.builder()
                .id(pkg.getId())
                .code(pkg.getCode())
                .name(pkg.getName())
                .description(pkg.getDescription())
                .packageType(pkg.getPackageType())
                .subjectId(pkg.getSubjectId())
                .price(pkg.getPrice())
                .originalPrice(pkg.getOriginalPrice())
                .examCount(examCount)
                .durationDays(pkg.getDurationDays())
                .aiDailyQuota(pkg.getAiDailyQuota())
                .isActive(pkg.getIsActive())
                .createdAt(pkg.getCreatedAt())
                .updatedAt(pkg.getUpdatedAt())
                .build();
    }

    private PackageDetailResponse toDetail(ExamPackage pkg) {
        List<PackageExam> mappings = packageExamRepository.findByPackageId(pkg.getId());
        List<Long> examIds = mappings.stream().map(PackageExam::getExamId).toList();
        Map<Long, Exam> examMap = examIds.isEmpty()
                ? Collections.emptyMap()
                : examRepository.findAllById(examIds).stream()
                        .collect(Collectors.toMap(Exam::getId, Function.identity()));

        List<PackageDetailResponse.IncludedExamItem> exams = examIds.stream()
                .map(examMap::get)
                .filter(e -> e != null)
                .map(e -> PackageDetailResponse.IncludedExamItem.builder()
                        .id(e.getId())
                        .examCode(e.getExamCode())
                        .title(e.getTitle())
                        .subjectId(e.getSubjectId())
                        .difficulty(e.getDifficulty())
                        .pricingType(e.getPricingType())
                        .price(e.getPrice())
                        .build())
                .toList();

        return PackageDetailResponse.builder()
                .id(pkg.getId())
                .code(pkg.getCode())
                .name(pkg.getName())
                .description(pkg.getDescription())
                .packageType(pkg.getPackageType())
                .subjectId(pkg.getSubjectId())
                .price(pkg.getPrice())
                .originalPrice(pkg.getOriginalPrice())
                .examCount(exams.size())
                .durationDays(pkg.getDurationDays())
                .aiDailyQuota(pkg.getAiDailyQuota())
                .isActive(pkg.getIsActive())
                .createdAt(pkg.getCreatedAt())
                .updatedAt(pkg.getUpdatedAt())
                .exams(exams)
                .build();
    }
}
