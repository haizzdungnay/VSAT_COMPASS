package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.request.AdminPackageCreateRequest;
import com.vsatcompass.api.dto.request.AdminPackageUpdateRequest;
import com.vsatcompass.api.dto.response.PackageDetailResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamPackage;
import com.vsatcompass.api.entity.PackageExam;
import com.vsatcompass.api.entity.enums.Difficulty;
import com.vsatcompass.api.entity.enums.ExamPricingType;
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
                .difficulty(Difficulty.MEDIUM).pricingType(ExamPricingType.PACKAGE).price(BigDecimal.ZERO).build();
        Exam ex2 = Exam.builder().id(12L).examCode("E12").title("Exam 12").subjectId(1L)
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
}
