package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.AdminSessionDetailResponse;
import com.vsatcompass.api.dto.response.AdminSessionSummaryResponse;
import com.vsatcompass.api.entity.Exam;
import com.vsatcompass.api.entity.ExamSession;
import com.vsatcompass.api.entity.ExamVariant;
import com.vsatcompass.api.entity.ExamWindow;
import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.ExamVariantRepository;
import com.vsatcompass.api.repository.ExamWindowRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AdminSessionService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminSessionServiceImpl implements AdminSessionService {

    private static final int EXPORT_MAX_ROWS = 5000;
    private static final int PROCTORING_AUTO_SUBMIT_LIMIT = 3;

    private static final String[] EXPORT_HEADERS = {
            "STT", "Mã phiên", "Họ tên thí sinh", "Email", "Mã đề thi", "Tên đề thi",
            "Mã ca thi", "Mã đề hoán vị", "Trạng thái", "Điểm thô", "Điểm tối đa",
            "Điểm %", "Câu đúng", "Tổng câu", "Thời gian (giây)", "Số vi phạm",
            "Thu bài tự động", "Bắt đầu", "Nộp bài"
    };

    private final ExamSessionRepository examSessionRepository;
    private final UserRepository userRepository;
    private final ExamRepository examRepository;
    private final ExamWindowRepository examWindowRepository;
    private final ExamVariantRepository examVariantRepository;

    @Override
    public Page<AdminSessionSummaryResponse> listSessions(
            Long examWindowId,
            Long examId,
            SessionStatus status,
            Integer minViolations,
            String keyword,
            Pageable pageable
    ) {
        KeywordFilter resolvedKeyword = resolveKeywordFilter(keyword);
        if (resolvedKeyword.emptyMatch()) {
            return Page.empty(pageable);
        }

        Specification<ExamSession> spec = buildSpecification(
                examWindowId, examId, status, minViolations, resolvedKeyword.userIds(), resolvedKeyword.examIds());

        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "startedAt"));

        Page<ExamSession> page = examSessionRepository.findAll(spec, effectivePageable);
        if (page.isEmpty()) {
            return Page.empty(effectivePageable);
        }

        BatchContext ctx = loadBatchContext(page.getContent());
        List<AdminSessionSummaryResponse> items = page.getContent().stream()
                .map(s -> toSummary(s, ctx))
                .toList();
        return new PageImpl<>(items, effectivePageable, page.getTotalElements());
    }

    @Override
    public AdminSessionDetailResponse getSessionDetail(Long sessionId) {
        ExamSession session = examSessionRepository.findById(sessionId)
                .orElseThrow(() -> AppException.notFound("ExamSession", sessionId));
        BatchContext ctx = loadBatchContext(List.of(session));
        AdminSessionSummaryResponse summary = toSummary(session, ctx);
        return AdminSessionDetailResponse.builder()
                .id(summary.getId())
                .examId(summary.getExamId())
                .examCode(summary.getExamCode())
                .examTitle(summary.getExamTitle())
                .examWindowId(summary.getExamWindowId())
                .windowCode(summary.getWindowCode())
                .windowTitle(summary.getWindowTitle())
                .userId(summary.getUserId())
                .studentName(summary.getStudentName())
                .studentEmail(summary.getStudentEmail())
                .mode(summary.getMode())
                .status(summary.getStatus())
                .variantCode(summary.getVariantCode())
                .rawScore(summary.getRawScore())
                .maxRawScore(summary.getMaxRawScore())
                .scorePercentage(summary.getScorePercentage())
                .correctCount(summary.getCorrectCount())
                .totalQuestions(summary.getTotalQuestions())
                .answeredCount(summary.getAnsweredCount())
                .violationCount(summary.getViolationCount())
                .autoSubmittedByProctoring(summary.getAutoSubmittedByProctoring())
                .timeSpentSeconds(summary.getTimeSpentSeconds())
                .startedAt(summary.getStartedAt())
                .submittedAt(summary.getSubmittedAt())
                .proctoringLogs(session.getProctoringLogs() != null ? session.getProctoringLogs() : List.of())
                .audioPlayCounts(session.getAudioPlayCounts() != null ? session.getAudioPlayCounts() : Map.of())
                .scoringProfileCode(session.getScoringProfileCode())
                .deviceType(session.getDeviceType())
                .build();
    }

    @Override
    public byte[] exportSessionsExcel(Long examWindowId, Long examId, SessionStatus status) {
        List<AdminSessionSummaryResponse> rows = loadRowsForExport(examWindowId, examId, status);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("BangDiem_VSAT");
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(headerFont);

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < EXPORT_HEADERS.length; c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(EXPORT_HEADERS[c]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < rows.size(); i++) {
                AdminSessionSummaryResponse r = rows.get(i);
                Row row = sheet.createRow(i + 1);
                Object[] values = toExportRowValues(i + 1, r);
                for (int c = 0; c < values.length; c++) {
                    Object val = values[c];
                    Cell cell = row.createCell(c);
                    if (val instanceof Number n) {
                        cell.setCellValue(n.doubleValue());
                    } else {
                        cell.setCellValue(sanitizeSpreadsheetCell(val != null ? String.valueOf(val) : ""));
                    }
                }
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tạo file Excel xuất bảng điểm", e);
        }
    }

    @Override
    public byte[] exportSessionsCsv(Long examWindowId, Long examId, SessionStatus status) {
        List<AdminSessionSummaryResponse> rows = loadRowsForExport(examWindowId, examId, status);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel on Windows
        sb.append(formatCsvLine(EXPORT_HEADERS)).append("\r\n");

        for (int i = 0; i < rows.size(); i++) {
            Object[] values = toExportRowValues(i + 1, rows.get(i));
            String[] strValues = new String[values.length];
            for (int c = 0; c < values.length; c++) {
                strValues[c] = values[c] != null ? String.valueOf(values[c]) : "";
            }
            sb.append(formatCsvLine(strValues)).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private List<AdminSessionSummaryResponse> loadRowsForExport(Long examWindowId, Long examId, SessionStatus status) {
        Specification<ExamSession> spec = buildSpecification(examWindowId, examId, status, null, null, null);
        Pageable pageable = PageRequest.of(0, EXPORT_MAX_ROWS,
                Sort.by(Sort.Order.desc("submittedAt"), Sort.Order.desc("startedAt")));
        Page<ExamSession> page = examSessionRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return List.of();
        }
        BatchContext ctx = loadBatchContext(page.getContent());
        return page.getContent().stream().map(s -> toSummary(s, ctx)).toList();
    }

    private Object[] toExportRowValues(int stt, AdminSessionSummaryResponse r) {
        return new Object[]{
                stt,
                r.getId(),
                safeStr(r.getStudentName()),
                safeStr(r.getStudentEmail()),
                safeStr(r.getExamCode()),
                safeStr(r.getExamTitle()),
                safeStr(r.getWindowCode()),
                safeStr(r.getVariantCode()),
                safeStr(r.getStatus()),
                r.getRawScore() != null ? r.getRawScore().doubleValue() : "",
                r.getMaxRawScore() != null ? r.getMaxRawScore().doubleValue() : "",
                r.getScorePercentage() != null ? r.getScorePercentage().doubleValue() : "",
                r.getCorrectCount() != null ? r.getCorrectCount() : 0,
                r.getTotalQuestions() != null ? r.getTotalQuestions() : 0,
                r.getTimeSpentSeconds() != null ? r.getTimeSpentSeconds() : 0,
                r.getViolationCount() != null ? r.getViolationCount() : 0,
                Boolean.TRUE.equals(r.getAutoSubmittedByProctoring()) ? "Có" : "Không",
                r.getStartedAt() != null ? r.getStartedAt().toString() : "",
                r.getSubmittedAt() != null ? r.getSubmittedAt().toString() : ""
        };
    }

    private static String safeStr(String value) {
        return value != null ? value : "";
    }

    private static String formatCsvLine(String[] fields) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) line.append(',');
            line.append(escapeCsvCell(fields[i]));
        }
        return line.toString();
    }

    private static String sanitizeSpreadsheetCell(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        char first = raw.charAt(0);
        if (isSpreadsheetFormulaTrigger(first)) {
            return "'" + raw;
        }
        String trimmed = raw.stripLeading();
        if (!trimmed.isEmpty() && isSpreadsheetFormulaTrigger(trimmed.charAt(0))) {
            return "'" + raw;
        }
        return raw;
    }

    private static boolean isSpreadsheetFormulaTrigger(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r' || c == '\n';
    }

    private static String escapeCsvCell(String raw) {
        String s = sanitizeSpreadsheetCell(raw);
        boolean needsQuotes = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        if (!needsQuotes) {
            return s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private record KeywordFilter(Set<Long> userIds, Set<Long> examIds, boolean emptyMatch) {}

    private KeywordFilter resolveKeywordFilter(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return new KeywordFilter(null, null, false);
        }
        String kw = escapeLike(keyword.trim().toLowerCase(Locale.ROOT));
        List<Long> rawUserIds = userRepository.findIdsByKeyword(kw);
        Set<Long> matchedUserIds = rawUserIds != null
                ? rawUserIds.stream().filter(Objects::nonNull).collect(Collectors.toSet())
                : Set.of();

        List<Long> rawExamIds = examRepository.findIdsByKeyword(kw);
        Set<Long> matchedExamIds = rawExamIds != null
                ? rawExamIds.stream().filter(Objects::nonNull).collect(Collectors.toSet())
                : Set.of();

        if (matchedUserIds.isEmpty() && matchedExamIds.isEmpty()) {
            return new KeywordFilter(Set.of(), Set.of(), true);
        }
        return new KeywordFilter(matchedUserIds, matchedExamIds, false);
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private Specification<ExamSession> buildSpecification(
            Long examWindowId,
            Long examId,
            SessionStatus status,
            Integer minViolations,
            Set<Long> matchedUserIds,
            Set<Long> matchedExamIds
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (examWindowId != null) {
                predicates.add(cb.equal(root.get("examWindowId"), examWindowId));
            }
            if (examId != null) {
                predicates.add(cb.equal(root.get("examId"), examId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (minViolations != null && minViolations > 0) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("violationCount"), minViolations));
            }
            if (matchedUserIds != null || matchedExamIds != null) {
                List<Predicate> kwOr = new ArrayList<>();
                if (matchedUserIds != null && !matchedUserIds.isEmpty()) {
                    kwOr.add(root.get("userId").in(matchedUserIds));
                }
                if (matchedExamIds != null && !matchedExamIds.isEmpty()) {
                    kwOr.add(root.get("examId").in(matchedExamIds));
                }
                if (!kwOr.isEmpty()) {
                    predicates.add(cb.or(kwOr.toArray(new Predicate[0])));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private record BatchContext(
            Map<Long, User> users,
            Map<Long, Exam> exams,
            Map<Long, ExamWindow> windows,
            Map<Long, ExamVariant> variants
    ) {}

    private BatchContext loadBatchContext(List<ExamSession> sessions) {
        Set<Long> userIds = sessions.stream().map(ExamSession::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> examIds = sessions.stream().map(ExamSession::getExamId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> windowIds = sessions.stream().map(ExamSession::getExamWindowId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> variantIds = sessions.stream().map(ExamSession::getVariantId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, User> users = new HashMap<>();
        if (!userIds.isEmpty()) {
            userRepository.findAllById(userIds).forEach(u -> users.put(u.getId(), u));
        }
        Map<Long, Exam> exams = new HashMap<>();
        if (!examIds.isEmpty()) {
            examRepository.findAllById(examIds).forEach(e -> exams.put(e.getId(), e));
        }
        Map<Long, ExamWindow> windows = new HashMap<>();
        if (!windowIds.isEmpty()) {
            examWindowRepository.findAllById(windowIds).forEach(w -> windows.put(w.getId(), w));
        }
        Map<Long, ExamVariant> variants = new HashMap<>();
        if (!variantIds.isEmpty()) {
            examVariantRepository.findAllById(variantIds).forEach(v -> variants.put(v.getId(), v));
        }
        return new BatchContext(users, exams, windows, variants);
    }

    private AdminSessionSummaryResponse toSummary(ExamSession s, BatchContext ctx) {
        User u = s.getUserId() != null ? ctx.users().get(s.getUserId()) : null;
        Exam e = s.getExamId() != null ? ctx.exams().get(s.getExamId()) : null;
        ExamWindow w = s.getExamWindowId() != null ? ctx.windows().get(s.getExamWindowId()) : null;
        ExamVariant v = s.getVariantId() != null ? ctx.variants().get(s.getVariantId()) : null;
        int violations = s.getViolationCount() != null ? s.getViolationCount() : 0;

        return AdminSessionSummaryResponse.builder()
                .id(s.getId())
                .examId(s.getExamId())
                .examCode(e != null ? e.getExamCode() : null)
                .examTitle(e != null ? e.getTitle() : null)
                .examWindowId(s.getExamWindowId())
                .windowCode(w != null ? w.getWindowCode() : null)
                .windowTitle(w != null ? (w.getTitle() != null && !w.getTitle().isBlank() ? w.getTitle() : w.getWindowCode()) : null)
                .userId(s.getUserId())
                .studentName(u != null ? u.getFullName() : null)
                .studentEmail(u != null ? u.getEmail() : null)
                .mode(s.getMode() != null ? s.getMode().name() : null)
                .status(s.getStatus() != null ? s.getStatus().name() : null)
                .variantCode(v != null ? v.getVariantCode() : null)
                .rawScore(s.getRawScore())
                .maxRawScore(s.getMaxRawScore())
                .scorePercentage(s.getScorePercentage())
                .correctCount(s.getCorrectCount())
                .totalQuestions(s.getTotalQuestions())
                .answeredCount(s.getAnsweredCount())
                .violationCount(violations)
                .autoSubmittedByProctoring(violations >= PROCTORING_AUTO_SUBMIT_LIMIT && s.getStatus() == SessionStatus.SUBMITTED)
                .timeSpentSeconds(s.getTimeSpentSeconds())
                .startedAt(s.getStartedAt())
                .submittedAt(s.getSubmittedAt())
                .build();
    }
}
