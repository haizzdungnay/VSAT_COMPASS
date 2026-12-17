package com.vsatcompass.api.security.filter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    @Test
    @DisplayName("spoofed X-Forwarded-For does not bypass rate limit when trustProxyHeaders=false")
    void spoofedXff_cannotBypassRateLimit() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
            req.setServletPath("/auth/login");
            req.setRemoteAddr("203.0.113.5");
            req.addHeader("X-Forwarded-For", "198.51.100." + i);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/auth/login");
        blockedReq.setServletPath("/auth/login");
        blockedReq.setRemoteAddr("203.0.113.5");
        blockedReq.addHeader("X-Forwarded-For", "198.51.100.250");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("when trustProxyHeaders=true, rightmost X-Forwarded-For IP is used instead of leftmost")
    void trustProxyHeaders_usesRightmostIp() {
        RateLimitFilter filter = new RateLimitFilter();
        ReflectionTestUtils.setField(filter, "trustProxyHeaders", true);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
        req.setRemoteAddr("10.0.0.1");
        req.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.77");

        assertThat(filter.resolveClientIp(req)).isEqualTo("198.51.100.77");
    }

    @Test
    @DisplayName("rate limits /ai/explain at 15 requests per minute")
    void aiExplain_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/ai/explain");
            req.setServletPath("/ai/explain");
            req.setRemoteAddr("203.0.113.99");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/ai/explain");
        blocked.setServletPath("/ai/explain");
        blocked.setRemoteAddr("203.0.113.99");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-5: rate limits POST /admissions/predict at 30 requests per minute")
    void admissionsPredict_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 30; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/admissions/predict");
            req.setServletPath("/admissions/predict");
            req.setRemoteAddr("203.0.113.77");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/admissions/predict");
        blocked.setServletPath("/admissions/predict");
        blocked.setRemoteAddr("203.0.113.77");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("when rateLimitEnabled=false, requests are not rate limited")
    void disabledRateLimit_allowsRequests() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        ReflectionTestUtils.setField(filter, "rateLimitEnabled", false);

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
            req.setServletPath("/auth/login");
            req.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("MON-1: rate limits GET /packages at 120 requests per minute")
    void packagesGet_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 120; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/packages");
            req.setServletPath("/packages");
            req.setRemoteAddr("203.0.113.55");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("GET", "/packages");
        blocked.setServletPath("/packages");
        blocked.setRemoteAddr("203.0.113.55");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("MON-2: rate limits POST /payments/orders at 15 requests per minute")
    void paymentOrdersPost_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/payments/orders");
            req.setServletPath("/payments/orders");
            req.setRemoteAddr("203.0.113.88");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/payments/orders");
        blocked.setServletPath("/payments/orders");
        blocked.setRemoteAddr("203.0.113.88");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("P1-6: rate limits GET /payments/orders/{code}, POST /payments/orders/{code}/cancel, and webhook allows >120/min")
    void paymentOrderStatusCancelAndWebhookLimits() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/payments/orders/VSATABCD1234");
            req.setServletPath("/payments/orders/VSATABCD1234");
            req.setRemoteAddr("203.0.113.89");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest statusBlocked = new MockHttpServletRequest("GET", "/payments/orders/VSATABCD1234");
        statusBlocked.setServletPath("/payments/orders/VSATABCD1234");
        statusBlocked.setRemoteAddr("203.0.113.89");
        MockHttpServletResponse statusBlockedRes = new MockHttpServletResponse();
        filter.doFilter(statusBlocked, statusBlockedRes, new MockFilterChain());
        assertThat(statusBlockedRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/payments/orders/VSATABCD1234/cancel");
            req.setServletPath("/payments/orders/VSATABCD1234/cancel");
            req.setRemoteAddr("203.0.113.90");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest cancelBlocked = new MockHttpServletRequest("POST", "/payments/orders/VSATABCD1234/cancel");
        cancelBlocked.setServletPath("/payments/orders/VSATABCD1234/cancel");
        cancelBlocked.setRemoteAddr("203.0.113.90");
        MockHttpServletResponse cancelBlockedRes = new MockHttpServletResponse();
        filter.doFilter(cancelBlocked, cancelBlockedRes, new MockFilterChain());
        assertThat(cancelBlockedRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 150; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/payments/webhook/sepay");
            req.setServletPath("/payments/webhook/sepay");
            req.setRemoteAddr("203.0.113.91");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("AUTH-1: rate limits /auth/forgot-password (5/15m), /auth/google (15/1m), DELETE /auth/me (5/1h)")
    void authLifecycleEndpoints_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/forgot-password");
            req.setServletPath("/auth/forgot-password");
            req.setRemoteAddr("203.0.113.95");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest forgotBlocked = new MockHttpServletRequest("POST", "/auth/forgot-password");
        forgotBlocked.setServletPath("/auth/forgot-password");
        forgotBlocked.setRemoteAddr("203.0.113.95");
        MockHttpServletResponse forgotRes = new MockHttpServletResponse();
        filter.doFilter(forgotBlocked, forgotRes, new MockFilterChain());
        assertThat(forgotRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/google");
            req.setServletPath("/auth/google");
            req.setRemoteAddr("203.0.113.96");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest googleBlocked = new MockHttpServletRequest("POST", "/auth/google");
        googleBlocked.setServletPath("/auth/google");
        googleBlocked.setRemoteAddr("203.0.113.96");
        MockHttpServletResponse googleRes = new MockHttpServletResponse();
        filter.doFilter(googleBlocked, googleRes, new MockFilterChain());
        assertThat(googleRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("DELETE", "/auth/me");
            req.setServletPath("/auth/me");
            req.setRemoteAddr("203.0.113.97");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest deleteBlocked = new MockHttpServletRequest("DELETE", "/auth/me");
        deleteBlocked.setServletPath("/auth/me");
        deleteBlocked.setRemoteAddr("203.0.113.97");
        MockHttpServletResponse deleteRes = new MockHttpServletResponse();
        filter.doFilter(deleteBlocked, deleteRes, new MockFilterChain());
        assertThat(deleteRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("P2-5: rate limits GET /practice/questions (60/1m) and PUT /auth/me/password (10/15m)")
    void practiceQuestionsAndChangePassword_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/practice/questions");
            req.setServletPath("/practice/questions");
            req.setRemoteAddr("203.0.113.98");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest pqBlocked = new MockHttpServletRequest("GET", "/practice/questions");
        pqBlocked.setServletPath("/practice/questions");
        pqBlocked.setRemoteAddr("203.0.113.98");
        MockHttpServletResponse pqRes = new MockHttpServletResponse();
        filter.doFilter(pqBlocked, pqRes, new MockFilterChain());
        assertThat(pqRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("PUT", "/auth/me/password");
            req.setServletPath("/auth/me/password");
            req.setRemoteAddr("203.0.113.99");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest cpBlocked = new MockHttpServletRequest("PUT", "/auth/me/password");
        cpBlocked.setServletPath("/auth/me/password");
        cpBlocked.setRemoteAddr("203.0.113.99");
        MockHttpServletResponse cpRes = new MockHttpServletResponse();
        filter.doFilter(cpBlocked, cpRes, new MockFilterChain());
        assertThat(cpRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("P0-1 & P1-6: rate limits /leaderboard, /auth/me/leaderboard, and POST /media/avatar")
    void leaderboardAndAvatarEndpoints_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/leaderboard");
            req.setServletPath("/leaderboard");
            req.setRemoteAddr("203.0.113.101");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest lbBlocked = new MockHttpServletRequest("GET", "/leaderboard");
        lbBlocked.setServletPath("/leaderboard");
        lbBlocked.setRemoteAddr("203.0.113.101");
        MockHttpServletResponse lbRes = new MockHttpServletResponse();
        filter.doFilter(lbBlocked, lbRes, new MockFilterChain());
        assertThat(lbRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("PATCH", "/auth/me/leaderboard");
            req.setServletPath("/auth/me/leaderboard");
            req.setRemoteAddr("203.0.113.102");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest mePatchBlocked = new MockHttpServletRequest("PATCH", "/auth/me/leaderboard");
        mePatchBlocked.setServletPath("/auth/me/leaderboard");
        mePatchBlocked.setRemoteAddr("203.0.113.102");
        MockHttpServletResponse mePatchRes = new MockHttpServletResponse();
        filter.doFilter(mePatchBlocked, mePatchRes, new MockFilterChain());
        assertThat(mePatchRes.getStatus()).isEqualTo(429);

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/media/avatar");
            req.setServletPath("/media/avatar");
            req.setRemoteAddr("203.0.113.103");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest avatarBlocked = new MockHttpServletRequest("POST", "/media/avatar");
        avatarBlocked.setServletPath("/media/avatar");
        avatarBlocked.setRemoteAddr("203.0.113.103");
        MockHttpServletResponse avatarRes = new MockHttpServletResponse();
        filter.doFilter(avatarBlocked, avatarRes, new MockFilterChain());
        assertThat(avatarRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("P1-9: Redis mode executes atomic Lua script instead of non-atomic increment + expire")
    @SuppressWarnings("unchecked")
    void redisMode_executesAtomicLuaScript() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        org.springframework.data.redis.core.StringRedisTemplate redisTemplate =
                org.mockito.Mockito.mock(org.springframework.data.redis.core.StringRedisTemplate.class);
        ReflectionTestUtils.setField(filter, "cacheType", "redis");
        ReflectionTestUtils.setField(filter, "redisTemplate", redisTemplate);

        org.mockito.Mockito.when(redisTemplate.execute(
                        org.mockito.ArgumentMatchers.any(org.springframework.data.redis.core.script.RedisScript.class),
                        org.mockito.ArgumentMatchers.anyList(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(1L)
                .thenReturn(11L);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/auth/login");
        req1.setServletPath("/auth/login");
        req1.setRemoteAddr("198.51.100.1");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, new MockFilterChain());
        assertThat(res1.getStatus()).isEqualTo(200);

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/auth/login");
        req2.setServletPath("/auth/login");
        req2.setRemoteAddr("198.51.100.1");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, new MockFilterChain());
        assertThat(res2.getStatus()).isEqualTo(429);

        org.mockito.Mockito.verify(redisTemplate, org.mockito.Mockito.times(2)).execute(
                org.mockito.ArgumentMatchers.any(org.springframework.data.redis.core.script.RedisScript.class),
                org.mockito.ArgumentMatchers.eq(java.util.Collections.singletonList("vsat:rl:login:198.51.100.1")),
                org.mockito.ArgumentMatchers.eq("60000"));
        org.mockito.Mockito.verify(redisTemplate, org.mockito.Mockito.never()).opsForValue();
    }

    @Test
    @DisplayName("P1-4: rate limits PUT /auth/me at 15 requests per 15 minutes to protect BCrypt currentPassword check")
    void updateProfile_rateLimited() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("PUT", "/auth/me");
            req.setServletPath("/auth/me");
            req.setRemoteAddr("203.0.113.109");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("PUT", "/auth/me");
        blocked.setServletPath("/auth/me");
        blocked.setRemoteAddr("203.0.113.109");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("SEC-09: rate limits POST /sessions/*/submit at 20 requests/min without limiting GET answers")
    void sessionSubmit_rateLimited_getAnswersAllowed() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/sessions/1/submit");
            req.setServletPath("/sessions/1/submit");
            req.setRemoteAddr("203.0.113.210");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/sessions/1/submit");
        blocked.setServletPath("/sessions/1/submit");
        blocked.setRemoteAddr("203.0.113.210");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);

        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/sessions/1/answers");
        getReq.setServletPath("/sessions/1/answers");
        getReq.setRemoteAddr("203.0.113.210");
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        filter.doFilter(getReq, getRes, new MockFilterChain());
        assertThat(getRes.getStatus()).isEqualTo(200);
    }
}
