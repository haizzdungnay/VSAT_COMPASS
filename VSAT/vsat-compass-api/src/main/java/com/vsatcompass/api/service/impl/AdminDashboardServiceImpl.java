package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.response.AdminStatsResponse;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.SessionStatus;
import com.vsatcompass.api.entity.enums.TicketStatus;
import com.vsatcompass.api.entity.enums.TransactionStatus;
import com.vsatcompass.api.entity.enums.TransactionType;
import com.vsatcompass.api.repository.ExamRepository;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.TicketRepository;
import com.vsatcompass.api.repository.TransactionRepository;
import com.vsatcompass.api.repository.UserRepository;
import com.vsatcompass.api.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminDashboardServiceImpl implements AdminDashboardService {

    private final QuestionRepository questionRepository;
    private final ExamSessionRepository examSessionRepository;
    private final UserRepository userRepository;
    private final ExamRepository examRepository;
    private final TransactionRepository transactionRepository;
    private final TicketRepository ticketRepository;

    @Value("${app.timezone:Asia/Ho_Chi_Minh}")
    private String timezone = "Asia/Ho_Chi_Minh";

    @Override
    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        ZoneId zone = ZoneId.of(timezone);
        LocalDate today = LocalDate.now(zone);
        OffsetDateTime todayStart = today.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime todayEnd = today.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        int[] sessionsLast7Days = new int[7];
        for (int i = 0; i < 7; i++) {
            LocalDate day = today.minusDays(6 - i);
            OffsetDateTime dayStart = day.atStartOfDay(zone).toOffsetDateTime();
            OffsetDateTime dayEnd = day.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
            sessionsLast7Days[i] = (int) examSessionRepository.countSubmittedOnDay(
                    SessionStatus.SUBMITTED, dayStart, dayEnd);
        }

        BigDecimal revenue = transactionRepository.sumAmountByStatusAndTypeBetween(
                TransactionStatus.COMPLETED, TransactionType.PURCHASE, todayStart, todayEnd);
        long revenueToday = revenue != null ? revenue.longValue() : 0L;

        int errorTickets = (int) ticketRepository.countByStatusIn(List.of(
                TicketStatus.OPEN, TicketStatus.IN_PROGRESS));

        return AdminStatsResponse.builder()
                .pendingQuestions((int) questionRepository.countByStatus(QuestionStatus.PENDING_REVIEW))
                .revenueToday(revenueToday)
                .errorTickets(errorTickets)
                .totalExams((int) examRepository.count())
                .totalUsers((int) userRepository.count())
                .totalSessionsToday((int) examSessionRepository.countByStatusAndSubmittedAtBetween(
                        SessionStatus.SUBMITTED, todayStart, todayEnd))
                .sessionsLast7Days(sessionsLast7Days)
                .build();
    }
}
