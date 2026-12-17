package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.dto.response.PackageSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.enums.AuditAction;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.SubjectRepository;
import com.vsatcompass.api.service.AuditLogService;
import com.vsatcompass.api.service.PackageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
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

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Override
    public List<PackageSummaryResponse> listActivePackages() {
        List<ExamPackage> packages = examPackageRepository.findByIsActiveTrueOrderByPriceAscIdAsc();
        Map<Long, Integer> counts = countPublishedExamsByPackage(packages);
        return packages.stream()
                .map(pkg -> toSummary(pkg, counts.getOrDefault(pkg.getId(), 0)))
                .toList();
    }

    @Override
    public PackageDetailResponse getActivePackage(Long id) {
        ExamPackage pkg = examPackageRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> AppException.notFound("ExamPackage", id));
        return toDetail(pkg, true);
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
        return toDetail(pkg, false);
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
        List<Exam> exams = loadAndValidateAllExamsExist(distinctExamIds);

        boolean active = req.getIsActive() != null ? req.getIsActive() : true;
        if (active) {
            validateActivationReadiness(req.getPrice(), distinctExamIds, exams);
        }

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
                .isActive(active)
                .build();

        ExamPackage saved = examPackageRepository.save(pkg);
        savePackageExams(saved.getId(), distinctExamIds);

        log.info("Admin package created id={} code={} examCount={}",
                saved.getId(), saved.getCode(), distinctExamIds.size());
        if (auditLogService != null) {
            auditLogService.record(
                    AuditAction.PACKAGE_CREATE,
                    "EXAM_PACKAGE",
                    saved.getId(),
                    null,
                    Map.of("code", saved.getCode(), "price", saved.getPrice().toPlainString(),
                            "isActive", Boolean.TRUE.equals(saved.getIsActive()), "examCount", distinctExamIds.size()),
                    "Tạo gói đề thi mới"
            );
        }
        return toDetail(saved, false);
    }

    @Override
    @Transactional
    public PackageDetailResponse updatePackage(Long id, AdminPackageUpdateRequest req) {
        ExamPackage pkg = loadPackage(id);

        BigDecimal effectivePrice = req.getPrice() != null ? req.getPrice() : pkg.getPrice();
        BigDecimal effectiveOriginal;
        if (Boolean.TRUE.equals(req.getClearOriginalPrice())) {
            effectiveOriginal = null;
        } else if (req.getOriginalPrice() != null) {
            effectiveOriginal = req.getOriginalPrice();
        } else {
            effectiveOriginal = pkg.getOriginalPrice();
        }
        validatePrices(effectivePrice, effectiveOriginal);

        List<Long> effectiveExamIds;
        List<Exam> effectiveExams;
        if (req.getExamIds() != null) {
            effectiveExamIds = deduplicateIds(req.getExamIds());
            effectiveExams = loadAndValidateAllExamsExist(effectiveExamIds);
        } else {
            effectiveExamIds = packageExamRepository.findByPackageId(pkg.getId()).stream()
                    .map(PackageExam::getExamId)
                    .toList();
            effectiveExams = effectiveExamIds.isEmpty() ? Collections.emptyList() : examRepository.findAllById(effectiveExamIds);
        }

        boolean effectiveActive = req.getIsActive() != null ? req.getIsActive() : Boolean.TRUE.equals(pkg.getIsActive());
        if (effectiveActive) {
            validateActivationReadiness(effectivePrice, effectiveExamIds, effectiveExams);
        }

        Map<String, Object> oldSnapshot = new LinkedHashMap<>();
        oldSnapshot.put("price", pkg.getPrice() != null ? pkg.getPrice().toPlainString() : null);
        oldSnapshot.put("isActive", pkg.getIsActive());
        oldSnapshot.put("examCount", pkg.getExamCount());

        if (Boolean.TRUE.equals(req.getClearSubjectId())) {
            pkg.setSubjectId(null);
        } else if (req.getSubjectId() != null) {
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
        if (Boolean.TRUE.equals(req.getClearOriginalPrice())) {
            pkg.setOriginalPrice(null);
        } else if (req.getOriginalPrice() != null) {
            pkg.setOriginalPrice(req.getOriginalPrice());
        }
        if (Boolean.TRUE.equals(req.getClearDurationDays())) {
            pkg.setDurationDays(null);
        } else if (req.getDurationDays() != null) {
            pkg.setDurationDays(req.getDurationDays());
        }
        if (Boolean.TRUE.equals(req.getClearAiDailyQuota())) {
            pkg.setAiDailyQuota(null);
        } else if (req.getAiDailyQuota() != null) {
            pkg.setAiDailyQuota(req.getAiDailyQuota());
        }
        if (req.getIsActive() != null) {
            pkg.setIsActive(req.getIsActive());
        }

        if (req.getExamIds() != null) {
            packageExamRepository.deleteByPackageId(pkg.getId());
            packageExamRepository.flush();
            savePackageExams(pkg.getId(), effectiveExamIds);
            pkg.setExamCount(effectiveExamIds.size());
        }

        ExamPackage saved = examPackageRepository.save(pkg);
        log.info("Admin package updated id={} code={}", saved.getId(), saved.getCode());
        if (auditLogService != null) {
            Map<String, Object> newSnapshot = new LinkedHashMap<>();
            newSnapshot.put("price", saved.getPrice() != null ? saved.getPrice().toPlainString() : null);
            newSnapshot.put("isActive", saved.getIsActive());
            newSnapshot.put("examCount", saved.getExamCount());
            auditLogService.record(
                    AuditAction.PACKAGE_UPDATE,
                    "EXAM_PACKAGE",
                    saved.getId(),
                    oldSnapshot,
                    newSnapshot,
                    "Cập nhật thông tin gói đề thi"
            );
        }
        return toDetail(saved, false);
    }

    @Override
    @Transactional
    public PackageDetailResponse setPackageActive(Long id, boolean active) {
        ExamPackage pkg = loadPackage(id);
        boolean previous = Boolean.TRUE.equals(pkg.getIsActive());
        if (active) {
            List<Long> examIds = packageExamRepository.findByPackageId(pkg.getId()).stream()
                    .map(PackageExam::getExamId)
                    .toList();
            List<Exam> exams = examIds.isEmpty() ? Collections.emptyList() : examRepository.findAllById(examIds);
            validateActivationReadiness(pkg.getPrice(), examIds, exams);
        }
        pkg.setIsActive(active);
        ExamPackage saved = examPackageRepository.save(pkg);
        log.info("Admin package {} active={}", id, active);
        if (auditLogService != null) {
            auditLogService.record(
                    AuditAction.PACKAGE_UPDATE,
                    "EXAM_PACKAGE",
                    saved.getId(),
                    Map.of("isActive", previous),
                    Map.of("isActive", active, "code", saved.getCode()),
                    active ? "Kích hoạt gói đề thi" : "Tạm ngưng gói đề thi"
            );
        }
        return toDetail(saved, false);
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

    private List<Exam> loadAndValidateAllExamsExist(List<Long> examIds) {
        if (examIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Exam> found = examRepository.findAllById(examIds);
        if (found.size() != examIds.size()) {
            Set<Long> foundIds = found.stream().map(Exam::getId).collect(Collectors.toSet());
            Long missingId = examIds.stream().filter(id -> !foundIds.contains(id)).findFirst().orElse(null);
            throw AppException.notFound("Exam", missingId);
        }
        return found;
    }

    private void validateActivationReadiness(BigDecimal price, List<Long> examIds, List<Exam> exams) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw AppException.validationFailed("Gói đang mở bán phải có giá lớn hơn 0 VND");
        }
        if (examIds == null || examIds.isEmpty()) {
            throw AppException.validationFailed("Gói đang mở bán phải có ít nhất 1 đề thi");
        }
        if (exams == null || exams.size() != examIds.size()) {
            throw AppException.validationFailed("Một hoặc nhiều đề thi trong gói không tồn tại");
        }
        List<String> unpublished = exams.stream()
                .filter(e -> e.getStatus() != ExamStatus.PUBLISHED)
                .map(e -> e.getExamCode() != null ? e.getExamCode() : String.valueOf(e.getId()))
                .toList();
        if (!unpublished.isEmpty()) {
            throw AppException.validationFailed(
                    "Gói đang mở bán chỉ được chứa các đề thi ở trạng thái PUBLISHED (chưa phát hành: "
                            + String.join(", ", unpublished) + ")");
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

    private Map<Long, Integer> countPublishedExamsByPackage(List<ExamPackage> packages) {
        if (packages.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = packages.stream().map(ExamPackage::getId).toList();
        List<PackageExam> rows = packageExamRepository.findByPackageIdIn(ids);
        if (rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> examIds = rows.stream()
                .map(PackageExam::getExamId)
                .collect(Collectors.toSet());
        Set<Long> publishedExamIds = examRepository.findAllById(examIds).stream()
                .filter(e -> e.getStatus() == ExamStatus.PUBLISHED)
                .map(Exam::getId)
                .collect(Collectors.toSet());
        return rows.stream()
                .filter(r -> publishedExamIds.contains(r.getExamId()))
                .collect(Collectors.groupingBy(
                        PackageExam::getPackageId,
                        Collectors.collectingAndThen(Collectors.counting(), Long::intValue)));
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

    private PackageDetailResponse toDetail(ExamPackage pkg, boolean publishedExamsOnly) {
        List<PackageExam> mappings = packageExamRepository.findByPackageId(pkg.getId());
        List<Long> examIds = mappings.stream().map(PackageExam::getExamId).toList();
        Map<Long, Exam> examMap = examIds.isEmpty()
                ? Collections.emptyMap()
                : examRepository.findAllById(examIds).stream()
                        .collect(Collectors.toMap(Exam::getId, Function.identity()));

        List<PackageDetailResponse.IncludedExamItem> exams = examIds.stream()
                .map(examMap::get)
                .filter(e -> e != null && (!publishedExamsOnly || e.getStatus() == ExamStatus.PUBLISHED))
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
