package com.vsatcompass.api.service.impl;

import com.vsatcompass.api.dto.request.AiExplainRequest;
import com.vsatcompass.api.dto.response.AiExplainResponse;
import com.vsatcompass.api.entity.Question;
import com.vsatcompass.api.entity.QuestionOption;
import com.vsatcompass.api.entity.enums.QuestionStatus;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.repository.ExamSessionRepository;
import com.vsatcompass.api.repository.QuestionOptionRepository;
import com.vsatcompass.api.repository.QuestionRepository;
import com.vsatcompass.api.service.AiExplanationService;
import com.vsatcompass.api.service.EntitlementService;
import com.vsatcompass.api.service.llm.LlmClient;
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
            QuestionStatus.APPROVED,
            QuestionStatus.PUBLISHED
    );

    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final LlmClient llmClient;

    @Autowired(required = false)
    private ExamSessionRepository examSessionRepository;

    @Autowired(required = false)
    private EntitlementService entitlementService;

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

        enforceRateLimit(userId);

        String cacheKey = buildCacheKey(request.getQuestionId(), request.getSelectedOptionId());
        CachedExplanation cached = getCachedIfValid(cacheKey);
        if (cached != null) {
            return AiExplainResponse.builder()
                    .questionId(request.getQuestionId())
                    .explanation(cached.explanation())
                    .cached(true)
                    .build();
        }

        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> AppException.notFound("Question", request.getQuestionId()));
        if (!VISIBLE_STATUSES.contains(question.getStatus())) {
            throw AppException.notFound("Question", request.getQuestionId());
        }
        List<QuestionOption> options = questionOptionRepository
                .findByQuestionIdOrderByDisplayOrderAscIdAsc(question.getId());

        String prompt = buildPrompt(question, options, request.getSelectedOptionId());
        String explanation = llmClient.complete(prompt);
        putCacheEntry(cacheKey, explanation);

        return AiExplainResponse.builder()
                .questionId(question.getId())
                .explanation(explanation)
                .cached(false)
                .build();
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

    private static String buildCacheKey(Long questionId, Long selectedOptionId) {
        return questionId + ":" + (selectedOptionId != null ? selectedOptionId : "none");
    }

    private void enforceRateLimit(Long userId) {
        if (userId == null) return;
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
            int dailyQuota = (entitlementService != null && entitlementService.isVipUser(userId))
                    ? vipDailyQuota
                    : freeDailyQuota;
            if (state.minuteWindow().size() >= MAX_REQUESTS_PER_MINUTE
                    || state.dayWindow().size() >= dailyQuota) {
                throw AppException.rateLimitExceeded();
            }
            state.minuteWindow().addLast(now);
            state.dayWindow().addLast(now);
            state.setLastSeen(now);
        }
    }

    private String buildPrompt(Question question, List<QuestionOption> options, Long selectedOptionId) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Hay giai thich loi giai cau hoi V-SAT sau bang tieng Viet.\n\n");
        prompt.append("Cau hoi:\n").append(question.getQuestionText()).append("\n\n");
        prompt.append("Cac lua chon:\n");
        for (QuestionOption option : options) {
            prompt.append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n");
        }
        prompt.append("\nDap an dung:\n");
        options.stream()
                .filter(option -> Boolean.TRUE.equals(option.getIsCorrect()))
                .findFirst()
                .ifPresent(option -> prompt.append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n"));
        if (selectedOptionId != null) {
            options.stream()
                    .filter(option -> Objects.equals(option.getId(), selectedOptionId))
                    .findFirst()
                    .ifPresent(option -> prompt.append("\nHoc sinh da chon: ").append(option.getOptionLabel()).append(". ").append(option.getOptionText()).append("\n"));
        }
        if (question.getExplanation() != null && !question.getExplanation().isBlank()) {
            prompt.append("\nGiai thich goc:\n").append(question.getExplanation()).append("\n");
        }
        return prompt.toString();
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
