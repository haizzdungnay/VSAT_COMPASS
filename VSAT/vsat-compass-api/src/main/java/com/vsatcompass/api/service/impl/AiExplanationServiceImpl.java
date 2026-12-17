package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AiExplainRequest;
import com.vsatcompass.api.dto.response.AiExplainResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionMatchingChoice;
import com.vsatcompass.api.entity.QuestionMatchingItem;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.QuestionShortAnswerKey;
import com.vsatcompass.api.entity.QuestionTrueFalseItem;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.entity.enums.QuestionType;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionMatchingChoiceRepository;
import com.vsatcompass.api.repository.QuestionMatchingItemRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.repository.QuestionShortAnswerKeyRepository;
import com.vsatcompass.api.repository.QuestionTrueFalseItemRepository;
import com.vsatcompass.api.service.AiExplanationService;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.llm.LlmClient;
import com.vsatcompass.api.util.VsatFormatRules;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiExplanationServiceImpl implements AiExplanationService {

    private static final int MAX_REQUESTS_PER_MINUTE = 10;
    private static final int DEFAULT_FREE_DAILY_QUOTA = 10;
    private static final int DEFAULT_VIP_DAILY_QUOTA = 50;
    private static final int MAX_CACHE_ENTRIES = 1000;
    private static final int MAX_TRACKED_USERS = 10_000;
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final List<QuestionStatus> VISIBLE_STATUSES = List.of(
            QuestionStatus.PUBLISHED
    );

    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final LlmClient llmClient;

    @Autowired(required = false)
    private ExamSessionRepository examSessionRepository;

    @Autowired(required = false)
    private EntitlementService entitlementService;

    @Autowired(required = false)
    private QuestionShortAnswerKeyRepository questionShortAnswerKeyRepository;

    @Autowired(required = false)
    private QuestionMatchingChoiceRepository questionMatchingChoiceRepository;

    @Autowired(required = false)
    private QuestionMatchingItemRepository questionMatchingItemRepository;

    @Autowired(required = false)
    private QuestionTrueFalseItemRepository questionTrueFalseItemRepository;

    @Value("${app.ai.quota.free-daily:10}")
    private int freeDailyQuota = DEFAULT_FREE_DAILY_QUOTA;

    @Value("${app.ai.quota.vip-daily:50}")
    private int vipDailyQuota = DEFAULT_VIP_DAILY_QUOTA;

    private final Map<String, CachedExplanation> cache = new ConcurrentHashMap<>();
    private final Map<Long, UserRateState> requestTimesByUser = new ConcurrentHashMap<>();

    @Override
    public AiExplainResponse explain(Long userId, AiExplainRequest request) {
        if (userId != null && examSessionRepository != null
                && examSessionRepository.isQuestionLockedForUser(userId, request.getQuestionId())) {
            throw AppException.forbidden(
                    "Không thể xem giải thích AI cho câu hỏi thuộc bài thi đang diễn ra hoặc chưa công bố đáp án");
        }

        // Validate question status & selectedOptionId BEFORE cache lookup or quota consumption
        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> AppException.notFound("Question", request.getQuestionId()));
        if (!VISIBLE_STATUSES.contains(question.getStatus())) {
            throw AppException.notFound("Question", request.getQuestionId());
        }

        List<QuestionOption> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(question.getId());
        if (request.getSelectedOptionId() != null) {
            boolean belongsToQuestion = options.stream()
                    .anyMatch(opt -> Objects.equals(opt.getId(), request.getSelectedOptionId()));
            if (!belongsToQuestion) {
                throw AppException.badRequest("Option không thuộc câu hỏi này");
            }
        }

        String mode = normalizeMode(request.getMode());
        String studentSummary = normalizeStudentSummary(request.getStudentAnswerSummary());
        String cacheKey = buildCacheKey(question.getId(), request.getSelectedOptionId(), mode, studentSummary);
        CachedExplanation cached = getCachedIfValid(cacheKey);
        if (cached != null) {
            return AiExplainResponse.builder()
                    .questionId(question.getId())
                    .explanation(cached.explanation())
                    .cached(true)
                    .build();
        }

        // Compute user's daily quota OUTSIDE synchronized(state)
        int dailyQuota = resolveDailyQuota(userId);
        Instant quotaTicket = consumeQuota(userId, dailyQuota);

        try {
            String prompt = buildPrompt(question, options, request.getSelectedOptionId(), mode, studentSummary);
            String explanation = llmClient.complete(prompt);
            putCacheEntry(cacheKey, explanation);

            return AiExplainResponse.builder()
                    .questionId(question.getId())
                    .explanation(explanation)
                    .cached(false)
                    .build();
        } catch (RuntimeException ex) {
            refundQuota(userId, quotaTicket);
            throw ex;
        }
    }

    private int resolveDailyQuota(Long userId) {
        if (userId == null || entitlementService == null) {
            return freeDailyQuota;
        }
        Integer packageQuota = entitlementService.getActiveAiDailyQuota(userId);
        if (packageQuota != null && packageQuota > 0) {
            return packageQuota;
        }
        return entitlementService.isVipUser(userId) ? vipDailyQuota : freeDailyQuota;
    }

    private CachedExplanation getCachedIfValid(String cacheKey) {
        CachedExplanation entry = cache.get(cacheKey);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt().isBefore(Instant.now())) {
            cache.remove(cacheKey, entry);
            return null;
        }
        return entry;
    }

    private void putCacheEntry(String cacheKey, String explanation) {
        Instant now = Instant.now();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.keySet().stream().findFirst().ifPresent(cache::remove);
            }
        }
        cache.put(cacheKey, new CachedExplanation(explanation, now.plus(CACHE_TTL)));
    }

    private static String normalizeMode(String rawMode) {
        if (rawMode == null || rawMode.isBlank()) {
            return "EXPLAIN";
        }
        String upper = rawMode.trim().toUpperCase(java.util.Locale.ROOT);
        if ("HINT".equals(upper) || "TRAP_ANALYSIS".equals(upper)) {
            return upper;
        }
        return "EXPLAIN";
    }

    private static String normalizeStudentSummary(String rawSummary) {
        if (rawSummary == null || rawSummary.isBlank()) {
            return "";
        }
        String trimmed = rawSummary.trim();
        return trimmed.length() > 600 ? trimmed.substring(0, 600) : trimmed;
    }

    private static String buildCacheKey(Long questionId, Long selectedOptionId, String mode, String studentSummary) {
        String base = questionId + ":" + (selectedOptionId != null ? selectedOptionId : "none");
        if ("EXPLAIN".equals(mode) && studentSummary.isEmpty()) {
            return base;
        }
        String summaryHash = studentSummary.isEmpty() ? "" : ":" + Integer.toHexString(studentSummary.hashCode());
        return base + ":" + mode + summaryHash;
    }

    private Instant consumeQuota(Long userId, int dailyQuota) {
        if (userId == null) {
            return null;
        }
        Instant now = Instant.now();
        if (requestTimesByUser.size() >= MAX_TRACKED_USERS) {
            requestTimesByUser.entrySet().removeIf(e -> e.getValue().lastSeen().plus(Duration.ofDays(1)).isBefore(now));
            if (requestTimesByUser.size() >= MAX_TRACKED_USERS) {
                requestTimesByUser.keySet().stream().findFirst().ifPresent(requestTimesByUser::remove);
            }
        }
        UserRateState state = requestTimesByUser.computeIfAbsent(userId, ignored -> new UserRateState());
        synchronized (state) {
            while (!state.minuteWindow().isEmpty()
                    && Duration.between(state.minuteWindow().peekFirst(), now).toSeconds() >= 60) {
                state.minuteWindow().removeFirst();
            }
            while (!state.dayWindow().isEmpty()
                    && Duration.between(state.dayWindow().peekFirst(), now).toHours() >= 24) {
                state.dayWindow().removeFirst();
            }
            if (state.minuteWindow().size() >= MAX_REQUESTS_PER_MINUTE
                    || state.dayWindow().size() >= dailyQuota) {
                throw AppException.rateLimitExceeded();
            }
            state.minuteWindow().addLast(now);
            state.dayWindow().addLast(now);
            state.setLastSeen(now);
            return now;
        }
    }

    private void refundQuota(Long userId, Instant ticket) {
        if (userId == null || ticket == null) {
            return;
        }
        UserRateState state = requestTimesByUser.get(userId);
        if (state == null) {
            return;
        }
        synchronized (state) {
            state.minuteWindow().removeLastOccurrence(ticket);
            state.dayWindow().removeLastOccurrence(ticket);
        }
    }

    private String buildPrompt(
            Question question,
            List<QuestionOption> options,
            Long selectedOptionId,
            String mode,
            String studentSummary
    ) {
        QuestionType type = question.getQuestionType() != null
                ? question.getQuestionType()
                : QuestionType.SINGLE_CHOICE;

        StringBuilder prompt = new StringBuilder();
        if ("HINT".equals(mode)) {
            prompt.append("Hay dong vai gia su Socratic huong dan tung buoc (KHONG chot dap an ngay o cau dau) cho cau hoi V-SAT (dang ")
                    .append(type.name())
                    .append(") bang tieng Viet. Goi y cong thuc/huong tu duy theo tung buoc ngan gon de hoc sinh tu tim ra ket qua, cuoi cung moi kiem tra lai dap an dung.\n\n");
        } else if ("TRAP_ANALYSIS".equals(mode)) {
            prompt.append("Hay phan tich cac bay thuong gap va meo giai nhanh trong 15 giay cho cau hoi V-SAT (dang ")
                    .append(type.name())
                    .append(") sau bang tieng Viet. Neu ro sai lam de mac phai cua hoc sinh va cach loai tru nhanh.\n\n");
        } else {
            prompt.append("Hay giai thich loi giai cau hoi V-SAT (dang ").append(type.name()).append(") sau bang tieng Viet.\n\n");
        }
        prompt.append("Cau hoi:\n").append(question.getQuestionText()).append("\n\n");

        switch (type) {
            case TRUE_FALSE -> appendTrueFalsePrompt(prompt, question.getId(), options);
            case MATCHING -> appendMatchingPrompt(prompt, question.getId(), options);
            case SHORT_ANSWER -> appendShortAnswerPrompt(prompt, question.getId(), options);
            default -> appendChoicePrompt(prompt, options, selectedOptionId);
        }

        if (studentSummary != null && !studentSummary.isEmpty()) {
            prompt.append("\nBai lam hoc sinh da nhap:\n").append(studentSummary).append("\n")
                    .append("Hay doi chieu chi tiet cho nao dung, cho nao sai trong bai lam cua hoc sinh.\n");
        }

        if (question.getExplanation() != null && !question.getExplanation().isBlank()) {
            prompt.append("\nGiai thich goc:\n").append(question.getExplanation()).append("\n");
        }
        return prompt.toString();
    }

    private void appendChoicePrompt(StringBuilder prompt, List<QuestionOption> options, Long selectedOptionId) {
        prompt.append("Cac lua chon:\n");
        for (QuestionOption option : options) {
            prompt.append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n");
        }
        prompt.append("\nDap an dung:\n");
        options.stream()
                .filter(option -> Boolean.TRUE.equals(option.getIsCorrect()))
                .forEach(option -> prompt.append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n"));
        if (selectedOptionId != null) {
            options.stream()
                    .filter(option -> Objects.equals(option.getId(), selectedOptionId))
                    .findFirst()
                    .ifPresent(option -> prompt.append("\nHoc sinh da chon: ")
                            .append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n"));
        }
    }

    private void appendTrueFalsePrompt(StringBuilder prompt, Long questionId, List<QuestionOption> options) {
        if (options != null && !options.isEmpty()) {
            prompt.append("Cac menh de Dung/Sai:\n");
            for (int i = 0; i < options.size(); i++) {
                QuestionOption opt = options.get(i);
                String label = opt.getOptionLabel() != null && !opt.getOptionLabel().isBlank()
                        ? opt.getOptionLabel().trim()
                        : String.valueOf((char) ('a' + i));
                prompt.append(label).append(") ").append(opt.getOptionText()).append("\n");
            }
            prompt.append("\nDap an dung:\n");
            for (int i = 0; i < options.size(); i++) {
                QuestionOption opt = options.get(i);
                String label = opt.getOptionLabel() != null && !opt.getOptionLabel().isBlank()
                        ? opt.getOptionLabel().trim()
                        : String.valueOf((char) ('a' + i));
                String verdict = Boolean.TRUE.equals(opt.getIsCorrect()) ? "Dung" : "Sai";
                prompt.append(label).append(": ").append(verdict).append("\n");
            }
            return;
        }

        List<QuestionTrueFalseItem> tfItems = questionTrueFalseItemRepository != null
                ? questionTrueFalseItemRepository.findByQuestionIdOrderByDisplayOrderAsc(questionId)
                : List.of();
        prompt.append("Cac menh de Dung/Sai:\n");
        if (tfItems != null) {
            for (int i = 0; i < tfItems.size(); i++) {
                QuestionTrueFalseItem item = tfItems.get(i);
                String label = item.getItemKey() != null && !item.getItemKey().isBlank()
                        ? item.getItemKey().trim()
                        : String.valueOf((char) ('a' + i));
                prompt.append(label).append(") ").append(item.getStatementText()).append("\n");
            }
            prompt.append("\nDap an dung:\n");
            for (int i = 0; i < tfItems.size(); i++) {
                QuestionTrueFalseItem item = tfItems.get(i);
                String label = item.getItemKey() != null && !item.getItemKey().isBlank()
                        ? item.getItemKey().trim()
                        : String.valueOf((char) ('a' + i));
                String verdict = Boolean.TRUE.equals(item.getIsCorrect()) ? "Dung" : "Sai";
                prompt.append(label).append(": ").append(verdict).append("\n");
            }
        }
    }

    private void appendMatchingPrompt(StringBuilder prompt, Long questionId, List<QuestionOption> options) {
        List<QuestionMatchingItem> items = questionMatchingItemRepository != null
                ? questionMatchingItemRepository.findByQuestionIdOrderByDisplayOrderAsc(questionId)
                : List.of();
        List<QuestionMatchingChoice> choices = questionMatchingChoiceRepository != null
                ? questionMatchingChoiceRepository.findByQuestionIdOrderByDisplayOrderAsc(questionId)
                : List.of();

        prompt.append("Cot A (Cac muc can ghep):\n");
        if (items != null && !items.isEmpty()) {
            for (QuestionMatchingItem item : items) {
                prompt.append(item.getItemKey()).append(". ").append(item.getItemText()).append("\n");
            }
        } else {
            for (QuestionOption opt : options) {
                prompt.append(opt.getOptionLabel()).append(". ")
                        .append(VsatFormatRules.stripMatchingTarget(opt.getOptionText())).append("\n");
            }
        }

        if (choices != null && !choices.isEmpty()) {
            prompt.append("\nCot B (Cac phuong an ghep):\n");
            for (QuestionMatchingChoice choice : choices) {
                prompt.append(choice.getChoiceKey()).append(". ").append(choice.getChoiceText()).append("\n");
            }
        }

        prompt.append("\nDap an dung:\n");
        if (items != null && !items.isEmpty()) {
            for (QuestionMatchingItem item : items) {
                prompt.append(item.getItemKey()).append(" -> ").append(item.getCorrectChoiceKey()).append("\n");
            }
        } else {
            for (QuestionOption opt : options) {
                String target = VsatFormatRules.matchTarget(opt.getOptionText());
                prompt.append(opt.getOptionLabel()).append(" -> ").append(target).append("\n");
            }
        }
    }

    private void appendShortAnswerPrompt(StringBuilder prompt, Long questionId, List<QuestionOption> options) {
        prompt.append("Dap an dung:\n");
        boolean printed = false;
        if (questionShortAnswerKeyRepository != null) {
            Optional<QuestionShortAnswerKey> keyOpt = questionShortAnswerKeyRepository.findById(questionId);
            if (keyOpt.isPresent()) {
                QuestionShortAnswerKey key = keyOpt.get();
                if (key.getAcceptedAnswers() != null && !key.getAcceptedAnswers().isEmpty()) {
                    prompt.append(String.join(" | ", key.getAcceptedAnswers()));
                    printed = true;
                } else if (key.getNumericValue() != null) {
                    prompt.append(key.getNumericValue().stripTrailingZeros().toPlainString());
                    printed = true;
                }
                if (printed && key.getUnit() != null && !key.getUnit().isBlank()) {
                    prompt.append(" (don vi: ").append(key.getUnit().trim()).append(")");
                }
                if (printed && key.getNumericTolerance() != null && key.getNumericTolerance().signum() > 0) {
                    prompt.append(" (sai so cho phep: +/-").append(key.getNumericTolerance().stripTrailingZeros().toPlainString()).append(")");
                }
                if (printed) {
                    prompt.append("\n");
                }
            }
        }
        if (!printed) {
            for (QuestionOption opt : options) {
                if (Boolean.TRUE.equals(opt.getIsCorrect()) || options.size() == 1) {
                    if (opt.getOptionText() != null && !opt.getOptionText().isBlank()) {
                        prompt.append(opt.getOptionText().trim()).append("\n");
                        printed = true;
                        break;
                    }
                }
            }
        }
        if (!printed) {
            prompt.append("(Khong co dap an mau)\n");
        }
    }

    private record CachedExplanation(String explanation, Instant expiresAt) {}

    private static final class UserRateState {
        private final Deque<Instant> minuteWindow = new ArrayDeque<>();
        private final Deque<Instant> dayWindow = new ArrayDeque<>();
        private Instant lastSeen = Instant.now();

        Deque<Instant> minuteWindow() { return minuteWindow; }
        Deque<Instant> dayWindow() { return dayWindow; }
        Instant lastSeen() { return lastSeen; }
        void setLastSeen(Instant lastSeen) { this.lastSeen = lastSeen; }
    }
}
