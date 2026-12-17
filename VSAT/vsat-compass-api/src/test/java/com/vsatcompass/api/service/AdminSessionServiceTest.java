package com.vsatcompass.api.service;

import com.vsatcompass.api.dto.response.AdminSessionDetailResponse;
import com.vsatcompass.api.dto.response.AdminSessionSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.ExamVariant;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.SessionMode;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamVariantRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.impl.AdminSessionServiceImpl;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminSessionServiceTest {

    @Mock ExamSessionRepository examSessionRepository;
    @Mock UserRepository userRepository;
    @Mock ExamRepository examRepository;
    @Mock ExamWindowRepository examWindowRepository;
    @Mock ExamVariantRepository examVariantRepository;

    @InjectMocks AdminSessionServiceImpl adminSessionService;

    private ExamSession session1;
    private User student1;
    private Exam exam1;
    private ExamWindow window1;
    private ExamVariant variant1;

    @BeforeEach
    void setUp() {
        student1 = User.builder()
                .id(10L)
                .fullName("Nguyễn Văn An")
                .email("an.nv@vsat.com")
                .build();
        exam1 = Exam.builder()
                .id(20L)
                .examCode("VSAT_MATH_2026")
                .title("Đề Toán V-SAT 2026")
                .build();
        window1 = ExamWindow.builder()
                .id(30L)
                .examId(20L)
                .windowCode("CA_SANG_01")
                .title("Ca thi sáng 01")
                .build();
        variant1 = ExamVariant.builder()
                .id(40L)
                .examId(20L)
                .variantCode("101")
                .build();
        session1 = ExamSession.builder()
                .id(100L)
                .userId(10L)
                .examId(20L)
                .examWindowId(30L)
                .variantId(40L)
                .mode(SessionMode.MOCK_EXAM)
                .status(SessionStatus.SUBMITTED)
                .rawScore(new BigDecimal("126.00"))
                .maxRawScore(new BigDecimal("150.00"))
                .scorePercentage(new BigDecimal("84.00"))
                .correctCount(21)
                .totalQuestions(25)
                .answeredCount(25)
                .violationCount(3)
                .timeSpentSeconds(2700)
                .scoringProfileCode("VSAT_2026_DRAFT_SPEC_150")
                .deviceType("WEB")
                .proctoringLogs(List.of(Map.of("violationType", "TAB_SWITCHED", "timestamp", "2026-11-30T09:10:00Z")))
                .audioPlayCounts(Map.of("g:5", 2))
                .startedAt(OffsetDateTime.now().minusMinutes(50))
                .submittedAt(OffsetDateTime.now())
                .build();
    }

    @Test
    @DisplayName("listSessions batches User/Exam/Window/Variant lookups and marks autoSubmittedByProctoring")
    @SuppressWarnings("unchecked")
    void listSessions_batchesEnrichment() {
        Pageable pageable = PageRequest.of(0, 20);
        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1), pageable, 1));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        Page<AdminSessionSummaryResponse> page = adminSessionService.listSessions(
                30L, 20L, SessionStatus.SUBMITTED, 1, null, pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        AdminSessionSummaryResponse item = page.getContent().get(0);
        assertThat(item.getStudentName()).isEqualTo("Nguyễn Văn An");
        assertThat(item.getExamCode()).isEqualTo("VSAT_MATH_2026");
        assertThat(item.getWindowCode()).isEqualTo("CA_SANG_01");
        assertThat(item.getVariantCode()).isEqualTo("101");
        assertThat(item.getViolationCount()).isEqualTo(3);
        assertThat(item.getAutoSubmittedByProctoring()).isTrue();
    }

    @Test
    @DisplayName("listSessions returns empty page cleanly when keyword matches zero users and zero exams")
    @SuppressWarnings("unchecked")
    void listSessions_keywordNoMatch_returnsEmptyWithoutSqlInError() {
        when(userRepository.findIdsByKeyword("nonexistent\\_keyword\\_xyz")).thenReturn(List.of());
        when(examRepository.findIdsByKeyword("nonexistent\\_keyword\\_xyz")).thenReturn(List.of());

        Page<AdminSessionSummaryResponse> page = adminSessionService.listSessions(
                null, null, null, null, "nonexistent_keyword_xyz", PageRequest.of(0, 20));

        assertThat(page.isEmpty()).isTrue();
        verify(userRepository, never()).findAll(any(Specification.class));
        verify(examRepository, never()).findAll();
        verify(examSessionRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("P2-6: listSessions uses targeted findIdsByKeyword with LIKE wildcard escaping instead of findAll()")
    @SuppressWarnings("unchecked")
    void listSessions_keywordUsesTargetedDbIdQueriesWithEscaping() {
        Pageable pageable = PageRequest.of(0, 20);
        when(userRepository.findIdsByKeyword("vsat\\_math\\%")).thenReturn(List.of());
        when(examRepository.findIdsByKeyword("vsat\\_math\\%")).thenReturn(List.of(20L));
        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1), pageable, 1));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        Page<AdminSessionSummaryResponse> page = adminSessionService.listSessions(
                null, null, null, null, "  VSAT_MATH% ", pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        verify(userRepository).findIdsByKeyword("vsat\\_math\\%");
        verify(examRepository).findIdsByKeyword("vsat\\_math\\%");
        verify(userRepository, never()).findAll(any(Specification.class));
        verify(examRepository, never()).findAll();
    }

    @Test
    @DisplayName("getSessionDetail returns proctoringLogs and audioPlayCounts, or throws 404 when missing")
    void getSessionDetail_returnsLogsAndHandles404() {
        when(examSessionRepository.findById(100L)).thenReturn(Optional.of(session1));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        AdminSessionDetailResponse detail = adminSessionService.getSessionDetail(100L);
        assertThat(detail.getProctoringLogs()).hasSize(1);
        assertThat(detail.getAudioPlayCounts()).containsEntry("g:5", 2);
        assertThat(detail.getScoringProfileCode()).isEqualTo("VSAT_2026_DRAFT_SPEC_150");

        when(examSessionRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> adminSessionService.getSessionDetail(999L))
                .isInstanceOfSatisfying(AppException.class, ex ->
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    @DisplayName("exportSessionsExcel produces valid XLSX workbook with headers and session row")
    @SuppressWarnings("unchecked")
    void exportSessionsExcel_producesValidWorkbook() throws Exception {
        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1)));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        byte[] xlsx = adminSessionService.exportSessionsExcel(30L, null, SessionStatus.SUBMITTED);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            assertThat(header.getCell(2).getStringCellValue()).isEqualTo("Họ tên thí sinh");
            Row row1 = sheet.getRow(1);
            assertThat(row1.getCell(2).getStringCellValue()).isEqualTo("Nguyễn Văn An");
            assertThat(row1.getCell(7).getStringCellValue()).isEqualTo("101");
            assertThat(row1.getCell(9).getNumericCellValue()).isEqualTo(126.0);
        }
    }

    @Test
    @DisplayName("exportSessionsCsv includes UTF-8 BOM and neutralizes CSV formula injection")
    @SuppressWarnings("unchecked")
    void exportSessionsCsv_utf8BomAndFormulaInjectionSafe() {
        student1.setFullName("=cmd|' /C calc'!A0");
        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1)));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        byte[] csvBytes = adminSessionService.exportSessionsCsv(null, null, null);
        String csv = new String(csvBytes, StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("'=cmd|' /C calc'!A0");
        assertThat(csv).contains("VSAT_MATH_2026");
    }

    @Test
    @DisplayName("P2-3: exportSessionsExcel neutralizes formula injection prefixes (=, +, -, @, tab, cr) in string cells")
    @SuppressWarnings("unchecked")
    void exportSessionsExcel_neutralizesFormulaInjection() throws Exception {
        student1.setFullName("=HYPERLINK(\"http://evil\",\"click\")");
        student1.setEmail("+1234@evil.test");
        exam1.setTitle("-2+3");
        window1.setWindowCode("@SUM(A1:A2)");
        variant1.setVariantCode("\tIMPORTXML");

        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1)));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        byte[] xlsx = adminSessionService.exportSessionsExcel(null, null, null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Row row1 = wb.getSheetAt(0).getRow(1);
            assertThat(row1.getCell(2).getStringCellValue()).startsWith("'=");
            assertThat(row1.getCell(3).getStringCellValue()).startsWith("'+");
            assertThat(row1.getCell(5).getStringCellValue()).startsWith("'-");
            assertThat(row1.getCell(6).getStringCellValue()).startsWith("'@");
            assertThat(row1.getCell(7).getStringCellValue()).startsWith("'\t");
        }
    }

    @Test
    @DisplayName("P2-8: exportSessionsExcel and CSV neutralize leading-whitespace and leading-newline formula triggers")
    @SuppressWarnings("unchecked")
    void exportSessions_neutralizesLeadingWhitespaceAndNewlineFormulas() throws Exception {
        student1.setFullName("  =SUM(A1:A2)");
        exam1.setTitle("\n+1+2");
        when(examSessionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session1)));
        when(userRepository.findAllById(Set.of(10L))).thenReturn(List.of(student1));
        when(examRepository.findAllById(Set.of(20L))).thenReturn(List.of(exam1));
        when(examWindowRepository.findAllById(Set.of(30L))).thenReturn(List.of(window1));
        when(examVariantRepository.findAllById(Set.of(40L))).thenReturn(List.of(variant1));

        byte[] xlsx = adminSessionService.exportSessionsExcel(null, null, null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Row row1 = wb.getSheetAt(0).getRow(1);
            assertThat(row1.getCell(2).getStringCellValue()).isEqualTo("'  =SUM(A1:A2)");
            assertThat(row1.getCell(5).getStringCellValue()).isEqualTo("'\n+1+2");
        }

        String csv = new String(adminSessionService.exportSessionsCsv(null, null, null), StandardCharsets.UTF_8);
        assertThat(csv).contains("'  =SUM(A1:A2)").contains("\"'\n+1+2\"");
    }
}
