package com.vsatcompass.api.security.filter;

import com.vsatcompass.api.entity.User;
import com.vsatcompass.api.entity.enums.UserRole;
import com.vsatcompass.api.entity.enums.UserStatus;
import com.vsatcompass.api.security.jwt.JwtUtils;
import com.vsatcompass.api.security.service.CustomUserDetails;
import com.vsatcompass.api.security.service.CustomUserDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private CustomUserDetailsService userDetailsService;

    private JwtUtils jwtUtils;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtUtils = new JwtUtils();
        String secret = Base64.getEncoder().encodeToString(
                "vsat-test-secret-key-256bit-for-unit-testing-only-123456".getBytes(StandardCharsets.UTF_8));
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", secret);
        ReflectionTestUtils.setField(jwtUtils, "accessTokenExpirationMs", 900_000L);
        ReflectionTestUtils.setField(jwtUtils, "refreshTokenExpirationMs", 2_592_000_000L);
        filter = new JwtAuthenticationFilter(jwtUtils, userDetailsService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("refresh token presented as Bearer is rejected and does not authenticate")
    void refreshTokenAsBearer_rejected() throws Exception {
        String refresh = jwtUtils.generateRefreshToken(10L);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + refresh);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(userDetailsService);
    }

    @Test
    @DisplayName("locked user with valid access token is blocked from SecurityContext")
    void lockedUser_blockedFromAuthentication() throws Exception {
        String access = jwtUtils.generateAccessToken(10L, "locked@vsat.com", "STUDENT");
        User locked = User.builder()
                .id(10L)
                .email("locked@vsat.com")
                .fullName("Locked")
                .passwordHash("hash")
                .role(UserRole.STUDENT)
                .status(UserStatus.LOCKED)
                .build();
        when(userDetailsService.loadUserById(10L)).thenReturn(new CustomUserDetails(locked));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + access);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("active user with valid access token is authenticated")
    void activeUser_authenticated() throws Exception {
        String access = jwtUtils.generateAccessToken(11L, "active@vsat.com", "STUDENT");
        User active = User.builder()
                .id(11L)
                .email("active@vsat.com")
                .fullName("Active")
                .passwordHash("hash")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        when(userDetailsService.loadUserById(11L)).thenReturn(new CustomUserDetails(active));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + access);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("active@vsat.com");
    }
}
