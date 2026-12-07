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
}
