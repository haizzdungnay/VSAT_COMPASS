package com.vsatcompass.api.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsatcompass.api.dto.common.ApiResponse;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiting filter for auth, AI, exam start, practice grading, admissions, and ticket endpoints.
 * Uses bounded in-memory Bucket4j buckets with TTL eviction, or Redis counters when CACHE_TYPE=redis.
 */
@Slf4j
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_BUCKET_ENTRIES = 10_000;
    private static final long BUCKET_IDLE_TTL_MS = Duration.ofHours(2).toMillis();
    private static final DefaultRedisScript<Long> RATE_LIMIT_LUA_SCRIPT = createRateLimitLuaScript();

    private static DefaultRedisScript<Long> createRateLimitLuaScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText("""
                local current = redis.call('INCR', KEYS[1])
                if current == 1 or redis.call('PTTL', KEYS[1]) < 0 then
                    redis.call('PEXPIRE', KEYS[1], ARGV[1])
                end
                return current
                """);
        script.setResultType(Long.class);
        return script;
    }

    private final Map<String, BucketEntry> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    @Value("${app.security.trust-proxy-headers:false}")
    private boolean trustProxyHeaders = false;

    @Value("${app.security.rate-limit.enabled:true}")
    private boolean rateLimitEnabled = true;

    @Value("${spring.cache.type:simple}")
    private String cacheType = "simple";

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    public RateLimitFilter() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.findAndRegisterModules();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getServletPath();
        String method = request.getMethod();

        RatePolicy policy = resolvePolicy(method, path);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        if (!allowRequest(policy, clientIp)) {
            log.warn("Rate limit exceeded for IP {} on {} {}", clientIp, method, path);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");

            ApiResponse<Void> errorResponse = ApiResponse.error(
                    "RATE_LIMIT_EXCEEDED",
                    "Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau."
            );
            objectMapper.writeValue(response.getOutputStream(), errorResponse);
            return;
        }

        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!rateLimitEnabled) {
            return true;
        }
        String path = request.getServletPath();
        return !(path.startsWith("/auth/")
                || path.startsWith("/ai/")
                || path.equals("/practice/questions")
                || path.equals("/practice/grade")
                || path.equals("/sessions/start")
                || path.startsWith("/admissions/")
                || path.equals("/exams")
                || path.startsWith("/exams/")
                || path.equals("/packages")
                || path.startsWith("/packages/")
                || path.equals("/payments/orders")
                || path.startsWith("/payments/orders/")
                || path.startsWith("/payments/webhook/")
                || path.equals("/admin/media/upload")
                || path.equals("/collaborator/media/upload")
                || path.equals("/media/avatar")
                || path.equals("/media/stream")
                || path.equals("/leaderboard")
                || path.startsWith("/leaderboard/")
                || isRateLimitedSessionPath(path)
                || path.equals("/tickets"));
    }

    private boolean isRateLimitedSessionPath(String path) {
        if (!path.startsWith("/sessions/")) {
            return false;
        }
        return path.endsWith("/audio-plays")
                || path.endsWith("/answers")
                || path.endsWith("/submit")
                || path.endsWith("/client-submit")
                || path.endsWith("/violations");
    }

    private RatePolicy resolvePolicy(String method, String path) {
        if ("POST".equalsIgnoreCase(method)) {
            if ("/auth/login".equals(path)) return new RatePolicy("login", 10, Duration.ofMinutes(1));
            if ("/auth/register".equals(path)) return new RatePolicy("register", 5, Duration.ofHours(1));
            if ("/auth/refresh".equals(path)) return new RatePolicy("refresh", 30, Duration.ofMinutes(1));
            if ("/auth/logout".equals(path)) return new RatePolicy("logout", 30, Duration.ofMinutes(1));
            if ("/auth/forgot-password".equals(path)) return new RatePolicy("forgot_password", 5, Duration.ofMinutes(15));
            if ("/auth/reset-password".equals(path)) return new RatePolicy("reset_password", 10, Duration.ofMinutes(15));
            if ("/auth/verify-email/send".equals(path)) return new RatePolicy("verify_email_send", 5, Duration.ofMinutes(15));
            if ("/auth/verify-email/confirm".equals(path)) return new RatePolicy("verify_email_confirm", 10, Duration.ofMinutes(15));
            if ("/auth/google".equals(path)) return new RatePolicy("google_login", 15, Duration.ofMinutes(1));
            if ("/ai/explain".equals(path)) return new RatePolicy("ai_explain", 15, Duration.ofMinutes(1));
            if ("/practice/grade".equals(path)) return new RatePolicy("practice_grade", 60, Duration.ofMinutes(1));
            if ("/sessions/start".equals(path)) return new RatePolicy("session_start", 30, Duration.ofMinutes(1));
            if ("/admissions/predict".equals(path)) return new RatePolicy("admissions_predict", 30, Duration.ofMinutes(1));
            if ("/payments/orders".equals(path)) return new RatePolicy("payment_order_create", 15, Duration.ofMinutes(1));
            if (path.startsWith("/payments/orders/") && path.endsWith("/cancel")) {
                return new RatePolicy("payment_order_cancel", 15, Duration.ofMinutes(1));
            }
            if (path.startsWith("/payments/webhook/")) return new RatePolicy("payment_webhook", 600, Duration.ofMinutes(1));
            if ("/admin/media/upload".equals(path) || "/collaborator/media/upload".equals(path)) {
                return new RatePolicy("media_upload", 30, Duration.ofMinutes(1));
            }
            if ("/media/avatar".equals(path)) {
                return new RatePolicy("media_avatar_upload", 15, Duration.ofMinutes(1));
            }
            if (path.startsWith("/sessions/") && path.endsWith("/audio-plays")) {
                return new RatePolicy("session_audio_play", 30, Duration.ofMinutes(1));
            }
            if (path.startsWith("/sessions/") && path.endsWith("/answers")) {
                return new RatePolicy("session_answer_save", 120, Duration.ofMinutes(1));
            }
            if (path.startsWith("/sessions/") && (path.endsWith("/submit") || path.endsWith("/client-submit"))) {
                return new RatePolicy("session_submit", 20, Duration.ofMinutes(1));
            }
            if (path.startsWith("/sessions/") && path.endsWith("/violations")) {
                return new RatePolicy("session_violations", 60, Duration.ofMinutes(1));
            }
            if ("/tickets".equals(path)) return new RatePolicy("tickets_post", 15, Duration.ofMinutes(1));
            return null;
        }
        if ("DELETE".equalsIgnoreCase(method)) {
            if ("/auth/me".equals(path)) {
                return new RatePolicy("delete_account", 5, Duration.ofHours(1));
            }
        }
        if ("GET".equalsIgnoreCase(method)) {
            if (path.startsWith("/admissions/")) {
                return new RatePolicy("admissions_get", 60, Duration.ofMinutes(1));
            }
            if (path.equals("/practice/questions")) {
                return new RatePolicy("practice_questions_get", 60, Duration.ofMinutes(1));
            }
            if (path.equals("/exams") || path.startsWith("/exams/")) {
                return new RatePolicy("exams_get", 120, Duration.ofMinutes(1));
            }
            if (path.equals("/packages") || path.startsWith("/packages/")) {
                return new RatePolicy("packages_get", 120, Duration.ofMinutes(1));
            }
            if (path.startsWith("/payments/orders/")) {
                return new RatePolicy("payment_order_status", 60, Duration.ofMinutes(1));
            }
            if ("/media/stream".equals(path)) {
                return new RatePolicy("media_stream", 120, Duration.ofMinutes(1));
            }
            if ("/leaderboard".equals(path) || path.startsWith("/leaderboard/")) {
                return new RatePolicy("leaderboard_get", 60, Duration.ofMinutes(1));
            }
            if ("/auth/me/leaderboard".equals(path)) {
                return new RatePolicy("leaderboard_me_get", 60, Duration.ofMinutes(1));
            }
        }
        if ("PATCH".equalsIgnoreCase(method)) {
            if ("/auth/me/leaderboard".equals(path)) {
                return new RatePolicy("leaderboard_me_patch", 20, Duration.ofMinutes(1));
            }
        }
        if ("PUT".equalsIgnoreCase(method)) {
            if ("/auth/me/password".equals(path)) {
                return new RatePolicy("change_password", 10, Duration.ofMinutes(15));
            }
            if ("/auth/me".equals(path)) {
                return new RatePolicy("update_profile", 15, Duration.ofMinutes(15));
            }
        }
        return null;
    }

    private boolean allowRequest(RatePolicy policy, String clientIp) {
        if (redisTemplate != null && "redis".equalsIgnoreCase(cacheType)) {
            try {
                String redisKey = "vsat:rl:" + policy.key() + ":" + clientIp;
                Long count = redisTemplate.execute(
                        RATE_LIMIT_LUA_SCRIPT,
                        Collections.singletonList(redisKey),
                        String.valueOf(policy.window().toMillis())
                );
                return count == null || count <= policy.capacity();
            } catch (Exception ex) {
                log.warn("Redis rate limit fallback to in-memory: {}", ex.getMessage());
            }
        }

        long nowMs = System.currentTimeMillis();
        if (buckets.size() >= MAX_BUCKET_ENTRIES) {
            buckets.entrySet().removeIf(e -> nowMs - e.getValue().lastAccessMs() > BUCKET_IDLE_TTL_MS);
            if (buckets.size() >= MAX_BUCKET_ENTRIES) {
                buckets.keySet().stream().findFirst().ifPresent(buckets::remove);
            }
        }

        String mapKey = policy.key() + ":" + clientIp;
        BucketEntry entry = buckets.compute(mapKey, (k, existing) -> {
            if (existing == null || (nowMs - existing.lastAccessMs() > BUCKET_IDLE_TTL_MS)) {
                return new BucketEntry(createBucket(policy), nowMs);
            }
            existing.setLastAccessMs(nowMs);
            return existing;
        });
        return entry.bucket().tryConsume(1);
    }

    /**
     * Resolve client IP safely.
     * By default uses request.getRemoteAddr() (normalized by server.forward-headers-strategy=native).
     * When trustProxyHeaders=true, reads the rightmost hop from X-Forwarded-For to prevent client spoofing.
     */
    String resolveClientIp(HttpServletRequest request) {
        if (trustProxyHeaders) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] parts = xff.split(",");
                for (int i = parts.length - 1; i >= 0; i--) {
                    String candidate = parts[i].trim();
                    if (!candidate.isEmpty()) {
                        return candidate;
                    }
                }
            }
        }
        return request.getRemoteAddr();
    }

    private Bucket createBucket(RatePolicy policy) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(policy.capacity())
                        .refillIntervally(policy.capacity(), policy.window())
                        .build())
                .build();
    }

    private record RatePolicy(String key, long capacity, Duration window) {}

    private static final class BucketEntry {
        private final Bucket bucket;
        private volatile long lastAccessMs;

        BucketEntry(Bucket bucket, long lastAccessMs) {
            this.bucket = bucket;
            this.lastAccessMs = lastAccessMs;
        }

        Bucket bucket() { return bucket; }
        long lastAccessMs() { return lastAccessMs; }
        void setLastAccessMs(long lastAccessMs) { this.lastAccessMs = lastAccessMs; }
    }
}
