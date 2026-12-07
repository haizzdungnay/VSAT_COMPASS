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
}
