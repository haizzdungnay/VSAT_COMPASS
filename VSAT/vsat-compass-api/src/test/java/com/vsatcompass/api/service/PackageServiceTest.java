package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamPricingType;
import com.vsatcompass.api.entity.enums.ExamStatus;
import com.vsatcompass.api.entity.enums.PackageType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamPackageRepository;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.PackageExamRepository;
import com.vsatcompass.api.repository.SubjectRepository;
import com.vsatcompass.api.service.impl.PackageServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PackageService - MON-1 exam package management")
class PackageServiceTest {

    @Mock ExamPackageRepository examPackageRepository;
    @Mock PackageExamRepository packageExamRepository;
    @Mock ExamRepository examRepository;
    @Mock SubjectRepository subjectRepository;

    @InjectMocks PackageServiceImpl packageService;

    @Test
    @DisplayName("createPackage validates code, originalPrice, exams and persists mappings")
    void createPackage_happyPath() {
        Exam ex1 = Exam.builder().id(11L).examCode("E11").title("Exam 11").subjectId(1L)
                .status(ExamStatus.PUBLISHED)
                .difficulty(Difficulty.MEDIUM).pricingType(ExamPricingType.PACKAGE).price(BigDecimal.ZERO).build();
        Exam ex2 = Exam.builder().id(12L).examCode("E12").title("Exam 12").subjectId(1L)
                .status(ExamStatus.PUBLISHED)
                .difficulty(Difficulty.HARD).pricingType(ExamPricingType.PAID).price(new BigDecimal("40000.00")).build();

        when(examPackageRepository.existsByCode("COMBO_VIP")).thenReturn(false);
        when(examRepository.findAllById(List.of(11L, 12L))).thenReturn(List.of(ex1, ex2));
        when(examPackageRepository.save(any(ExamPackage.class))).thenAnswer(inv -> {
            ExamPackage p = inv.getArgument(0);
            p.setId(5L);
            return p;
        });
        when(packageExamRepository.findByPackageId(5L)).thenReturn(List.of(
                PackageExam.builder().packageId(5L).examId(11L).build(),
                PackageExam.builder().packageId(5L).examId(12L).build()
        ));

        AdminPackageCreateRequest req = AdminPackageCreateRequest.builder()
                .code("COMBO_VIP")
                .name("Combo VIP")
                .packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("99000.00"))
                .originalPrice(new BigDecimal("150000.00"))
                .durationDays(90)
                .examIds(List.of(11L, 12L))
                .build();

        PackageDetailResponse detail = packageService.createPackage(req);

        assertThat(detail.getId()).isEqualTo(5L);
        assertThat(detail.getExamCount()).isEqualTo(2);
        assertThat(detail.getExams()).hasSize(2);
        verify(packageExamRepository).saveAll(any());
    }

    @Test
    @DisplayName("createPackage rejects originalPrice < price")
    void createPackage_invalidOriginalPriceThrowsValidation() {
        when(examPackageRepository.existsByCode("BAD_PRICE")).thenReturn(false);

        AdminPackageCreateRequest req = AdminPackageCreateRequest.builder()
                .code("BAD_PRICE")
                .name("Bad Price")
                .packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("100000.00"))
                .originalPrice(new BigDecimal("50000.00"))
                .build();

        assertThatThrownBy(() -> packageService.createPackage(req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED");
                });
    }

    @Test
    @DisplayName("updatePackage replaces exam mappings when examIds is provided")
    void updatePackage_replacesExams() {
        ExamPackage existing = ExamPackage.builder()
                .id(5L)
                .code("COMBO_VIP")
                .name("Old")
                .packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("99000.00"))
                .isActive(true)
                .build();
        Exam ex15 = Exam.builder().id(15L).examCode("E15").title("Exam 15").subjectId(1L)
                .status(ExamStatus.PUBLISHED)
                .difficulty(Difficulty.EASY).pricingType(ExamPricingType.PACKAGE).price(BigDecimal.ZERO).build();

        when(examPackageRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(examRepository.findAllById(List.of(15L))).thenReturn(List.of(ex15));
        when(examPackageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(packageExamRepository.findByPackageId(5L)).thenReturn(List.of(
                PackageExam.builder().packageId(5L).examId(15L).build()
        ));

        AdminPackageUpdateRequest req = AdminPackageUpdateRequest.builder()
                .name("New Name")
                .examIds(List.of(15L))
                .build();

        PackageDetailResponse updated = packageService.updatePackage(5L, req);

        assertThat(updated.getName()).isEqualTo("New Name");
        assertThat(updated.getExamCount()).isEqualTo(1);
        verify(packageExamRepository).deleteByPackageId(5L);
    }

    @Test
    @DisplayName("P1-4: createPackage rejects fractional VND price or originalPrice")
    void createPackage_fractionalPriceThrowsValidation() {
        when(examPackageRepository.existsByCode("FRAC_PRICE")).thenReturn(false);

        AdminPackageCreateRequest req = AdminPackageCreateRequest.builder()
                .code("FRAC_PRICE")
                .name("Fractional VND")
                .packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.40"))
                .build();

        assertThatThrownBy(() -> packageService.createPackage(req))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED");
                });
    }

    @Test
    @DisplayName("P1-5: getActivePackage filters included exams to PUBLISHED only")
    void getActivePackage_filtersNonPublishedExams() {
        ExamPackage pkg = ExamPackage.builder()
                .id(8L).code("PKG8").name("Combo 8").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.00")).isActive(true).build();
        Exam published = Exam.builder().id(1L).examCode("E1").title("Pub").subjectId(1L)
                .status(ExamStatus.PUBLISHED).difficulty(Difficulty.MEDIUM).pricingType(ExamPricingType.PACKAGE).build();
        Exam hidden = Exam.builder().id(2L).examCode("E2").title("Hidden").subjectId(1L)
                .status(ExamStatus.HIDDEN).difficulty(Difficulty.MEDIUM).pricingType(ExamPricingType.PACKAGE).build();

        when(examPackageRepository.findByIdAndIsActiveTrue(8L)).thenReturn(Optional.of(pkg));
        when(packageExamRepository.findByPackageId(8L)).thenReturn(List.of(
                PackageExam.builder().packageId(8L).examId(1L).build(),
                PackageExam.builder().packageId(8L).examId(2L).build()
        ));
        when(examRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(published, hidden));

        PackageDetailResponse detail = packageService.getActivePackage(8L);
        assertThat(detail.getExamCount()).isEqualTo(1);
        assertThat(detail.getExams()).extracting(PackageDetailResponse.IncludedExamItem::getId).containsExactly(1L);
    }

    @Test
    @DisplayName("P1-5: activating package rejects empty examIds, non-PUBLISHED exams, or non-positive price")
    void setPackageActive_validatesActivationRequirements() {
        ExamPackage emptyPkg = ExamPackage.builder()
                .id(9L).code("EMPTY").name("Empty").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.00")).isActive(false).build();
        when(examPackageRepository.findById(9L)).thenReturn(Optional.of(emptyPkg));
        when(packageExamRepository.findByPackageId(9L)).thenReturn(List.of());

        assertThatThrownBy(() -> packageService.setPackageActive(9L, true))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        ExamPackage draftExamPkg = ExamPackage.builder()
                .id(10L).code("DRAFT_EX").name("Draft").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.00")).isActive(false).build();
        when(examPackageRepository.findById(10L)).thenReturn(Optional.of(draftExamPkg));
        when(packageExamRepository.findByPackageId(10L)).thenReturn(List.of(
                PackageExam.builder().packageId(10L).examId(77L).build()));
        when(examRepository.findAllById(List.of(77L))).thenReturn(List.of(
                Exam.builder().id(77L).status(ExamStatus.DRAFT).build()));

        assertThatThrownBy(() -> packageService.setPackageActive(10L, true))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("P1-5: updatePackage supports explicitly clearing originalPrice and durationDays")
    void updatePackage_clearNullableFields() {
        ExamPackage existing = ExamPackage.builder()
                .id(11L).code("CLR").name("Clearable").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.00"))
                .originalPrice(new BigDecimal("80000.00"))
                .durationDays(90)
                .aiDailyQuota(50)
                .isActive(false)
                .build();
        when(examPackageRepository.findById(11L)).thenReturn(Optional.of(existing));
        when(examPackageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(packageExamRepository.findByPackageId(11L)).thenReturn(List.of());

        AdminPackageUpdateRequest req = AdminPackageUpdateRequest.builder()
                .clearOriginalPrice(true)
                .clearDurationDays(true)
                .clearAiDailyQuota(true)
                .build();

        PackageDetailResponse resp = packageService.updatePackage(11L, req);
        assertThat(resp.getOriginalPrice()).isNull();
        assertThat(resp.getDurationDays()).isNull();
        assertThat(resp.getAiDailyQuota()).isNull();
    }

    @Test
    @DisplayName("P2-1: listActivePackages counts ONLY PUBLISHED exams per package, matching getActivePackage")
    void listActivePackages_countsOnlyPublishedExams() {
        ExamPackage pkg = ExamPackage.builder()
                .id(12L).code("PKG12").name("Combo 12").packageType(PackageType.COMBO_PACK)
                .price(new BigDecimal("50000.00")).examCount(2).isActive(true).build();
        Exam published = Exam.builder().id(1L).status(ExamStatus.PUBLISHED).build();
        Exam hidden = Exam.builder().id(2L).status(ExamStatus.HIDDEN).build();

        when(examPackageRepository.findByIsActiveTrueOrderByPriceAscIdAsc()).thenReturn(List.of(pkg));
        when(packageExamRepository.findByPackageIdIn(List.of(12L))).thenReturn(List.of(
                PackageExam.builder().packageId(12L).examId(1L).build(),
                PackageExam.builder().packageId(12L).examId(2L).build()
        ));
        when(examRepository.findAllById(java.util.Set.of(1L, 2L))).thenReturn(List.of(published, hidden));

        var list = packageService.listActivePackages();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getExamCount()).isEqualTo(1);
    }
}
