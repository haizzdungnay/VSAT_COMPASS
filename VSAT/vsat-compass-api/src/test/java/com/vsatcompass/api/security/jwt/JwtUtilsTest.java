package com.vsatcompass.api.security.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilsTest {

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        String secret = Base64.getEncoder().encodeToString(
                "vsat-test-secret-key-256bit-for-unit-testing-only-123456".getBytes(StandardCharsets.UTF_8));
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", secret);
        ReflectionTestUtils.setField(jwtUtils, "accessTokenExpirationMs", 900_000L);
        ReflectionTestUtils.setField(jwtUtils, "refreshTokenExpirationMs", 2_592_000_000L);
    }

    @Test
    @DisplayName("access token carries typ=access and passes validateAccessToken")
    void accessToken_passesValidateAccessToken() {
        String token = jwtUtils.generateAccessToken(42L, "student@vsat.com", "STUDENT");

        assertThat(jwtUtils.validateToken(token)).isTrue();
        assertThat(jwtUtils.validateAccessToken(token)).isTrue();
        assertThat(jwtUtils.getTokenType(token)).isEqualTo(JwtUtils.TOKEN_TYPE_ACCESS);
        assertThat(jwtUtils.getUserIdFromToken(token)).isEqualTo(42L);
        assertThat(jwtUtils.getRoleFromToken(token)).isEqualTo("STUDENT");
    }

    @Test
    @DisplayName("refresh token carries typ=refresh and is rejected by validateAccessToken")
    void refreshToken_rejectedByValidateAccessToken() {
        String refreshToken = jwtUtils.generateRefreshToken(42L);

        assertThat(jwtUtils.validateToken(refreshToken)).isTrue();
        assertThat(jwtUtils.getTokenType(refreshToken)).isEqualTo(JwtUtils.TOKEN_TYPE_REFRESH);
        assertThat(jwtUtils.isAccessToken(refreshToken)).isFalse();
        assertThat(jwtUtils.validateAccessToken(refreshToken)).isFalse();
    }
}
