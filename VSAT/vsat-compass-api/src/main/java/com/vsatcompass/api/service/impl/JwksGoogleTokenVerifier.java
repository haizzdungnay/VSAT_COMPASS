package com.vsatcompass.api.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsatcompass.api.config.AuthProperties;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.GoogleTokenVerifier;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwksGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);
    private static final long MIN_CACHE_SECONDS = 300L;
    private static final long MAX_CACHE_SECONDS = 21_600L;
    private static final long DEFAULT_CACHE_SECONDS = 3_600L;
    private static final long REFRESH_COOLDOWN_SECONDS = 60L;
    private static final Set<String> ALLOWED_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );
    private static final Pattern MAX_AGE_PATTERN = Pattern.compile("max-age=(\\d+)");
    private static final ObjectMapper DEFAULT_OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();

    private final AuthProperties authProperties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT)
            .build();
    private final Object jwksLock = new Object();

    @Autowired(required = false)
    private ObjectMapper objectMapper;

    private volatile Map<String, RSAPublicKey> cachedKeys = Map.of();
    private volatile Instant cacheExpiresAt = Instant.EPOCH;
    private volatile Instant lastFetchAt = Instant.EPOCH;

    @Override
    public GoogleUserClaims verify(String idToken) {
        Set<String> allowedClientIds = parseAllowedClientIds();
        if (allowedClientIds.isEmpty()) {
            throw AppException.serviceUnavailable("Đăng nhập Google chưa được cấu hình");
        }
        if (idToken == null || idToken.isBlank()) {
            throw AppException.unauthorized("Thiếu Google ID token");
        }

        String trimmedToken = idToken.trim();
        HeaderInfo header = parseAndValidateHeader(trimmedToken);
        RSAPublicKey publicKey = resolveKey(header.kid());
        if (publicKey == null) {
            throw AppException.unauthorized("Không tìm thấy khóa xác thực Google phù hợp");
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(publicKey)
                    .clockSkewSeconds(60)
                    .build()
                    .parseSignedClaims(trimmedToken)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Invalid Google ID token: {}", ex.getMessage());
            throw AppException.unauthorized("Google ID token không hợp lệ hoặc đã hết hạn");
        }

        String issuer = claims.getIssuer();
        if (issuer == null || !ALLOWED_ISSUERS.contains(issuer)) {
            throw AppException.unauthorized("Google ID token issuer không hợp lệ");
        }

        Set<String> audience = claims.getAudience();
        boolean audienceMatches = audience != null && audience.stream().anyMatch(allowedClientIds::contains);
        if (!audienceMatches) {
            throw AppException.unauthorized("Google ID token không thuộc ứng dụng này");
        }

        String sub = claims.getSubject();
        String email = claims.get("email", String.class);
        if (claims.getExpiration() == null) {
            throw AppException.unauthorized("Google ID token thiếu thời hạn (exp)");
        }
        if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
            throw AppException.unauthorized("Google ID token thiếu thông tin định danh tài khoản");
        }

        boolean emailVerified = isClaimTrue(claims.get("email_verified"));
        if (!emailVerified) {
            throw AppException.unauthorized("Tài khoản Google chưa xác thực email");
        }

        String fullName = claims.get("name", String.class);
        String avatarUrl = claims.get("picture", String.class);

        return new GoogleUserClaims(
                sub.trim(),
                email.trim().toLowerCase(Locale.ROOT),
                fullName != null ? fullName.trim() : null,
                avatarUrl != null ? avatarUrl.trim() : null,
                true
        );
    }

    private HeaderInfo parseAndValidateHeader(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3 || parts[0].isBlank()) {
            throw AppException.unauthorized("Định dạng Google ID token không hợp lệ");
        }
        try {
            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            ObjectMapper mapper = objectMapper != null ? objectMapper : DEFAULT_OBJECT_MAPPER;
            JsonNode headerNode = mapper.readTree(new String(headerBytes, StandardCharsets.UTF_8));
            String alg = headerNode.path("alg").asText("");
            String kid = headerNode.path("kid").asText("");
            if (!"RS256".equals(alg) || kid.isBlank()) {
                throw AppException.unauthorized("Thuật toán hoặc khóa Google ID token không được hỗ trợ");
            }
            return new HeaderInfo(alg, kid);
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            throw AppException.unauthorized("Không thể giải mã header của Google ID token");
        }
    }

    private RSAPublicKey resolveKey(String kid) {
        Instant now = Instant.now();
        Map<String, RSAPublicKey> snapshot = cachedKeys;
        if (!now.isAfter(cacheExpiresAt) && snapshot.containsKey(kid)) {
            return snapshot.get(kid);
        }

        synchronized (jwksLock) {
            now = Instant.now();
            if (!now.isAfter(cacheExpiresAt) && cachedKeys.containsKey(kid)) {
                return cachedKeys.get(kid);
            }
            if (now.isAfter(cacheExpiresAt) || Duration.between(lastFetchAt, now).getSeconds() >= REFRESH_COOLDOWN_SECONDS) {
                fetchAndCacheJwks();
            }
            return cachedKeys.get(kid);
        }
    }

    private void fetchAndCacheJwks() {
        String jwksUrl = authProperties.getGoogle() != null ? authProperties.getGoogle().getJwksUrl() : null;
        if (jwksUrl == null || jwksUrl.isBlank()) {
            throw AppException.serviceUnavailable("Google JWKS URL chưa được cấu hình");
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(jwksUrl.trim()))
                    .timeout(HTTP_TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Failed to fetch Google JWKS status={}", response.statusCode());
                throw AppException.serviceUnavailable("Không thể lấy khóa xác thực từ Google");
            }

            ObjectMapper mapper = objectMapper != null ? objectMapper : DEFAULT_OBJECT_MAPPER;
            JsonNode root = mapper.readTree(response.body());
            JsonNode keysNode = root.path("keys");
            if (!keysNode.isArray()) {
                throw AppException.serviceUnavailable("Dữ liệu Google JWKS không hợp lệ");
            }

            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            Map<String, RSAPublicKey> fresh = new HashMap<>();
            for (JsonNode keyNode : keysNode) {
                if (!"RSA".equals(keyNode.path("kty").asText())) {
                    continue;
                }
                String kid = keyNode.path("kid").asText("");
                String nStr = keyNode.path("n").asText("");
                String eStr = keyNode.path("e").asText("");
                if (kid.isBlank() || nStr.isBlank() || eStr.isBlank()) {
                    continue;
                }
                BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(nStr));
                BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(eStr));
                RSAPublicKeySpec spec = new RSAPublicKeySpec(modulus, exponent);
                fresh.put(kid, (RSAPublicKey) keyFactory.generatePublic(spec));
            }

            long maxAgeSeconds = parseCacheMaxAge(response.headers().firstValue("Cache-Control").orElse(null));
            Instant now = Instant.now();
            this.cachedKeys = Map.copyOf(fresh);
            this.lastFetchAt = now;
            this.cacheExpiresAt = now.plusSeconds(maxAgeSeconds);
        } catch (AppException ex) {
            this.lastFetchAt = Instant.now();
            throw ex;
        } catch (Exception ex) {
            this.lastFetchAt = Instant.now();
            log.error("Error fetching/parsing Google JWKS: {}", ex.getMessage());
            throw AppException.serviceUnavailable("Không thể kết nối máy chủ xác thực Google");
        }
    }

    private Set<String> parseAllowedClientIds() {
        String raw = authProperties.getGoogle() != null ? authProperties.getGoogle().getClientIds() : null;
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static long parseCacheMaxAge(String cacheControl) {
        if (cacheControl != null) {
            Matcher matcher = MAX_AGE_PATTERN.matcher(cacheControl);
            if (matcher.find()) {
                try {
                    long parsed = Long.parseLong(matcher.group(1));
                    return Math.max(MIN_CACHE_SECONDS, Math.min(parsed, MAX_CACHE_SECONDS));
                } catch (NumberFormatException ignored) {
                    // fall through to default
                }
            }
        }
        return DEFAULT_CACHE_SECONDS;
    }

    private static boolean isClaimTrue(Object raw) {
        if (raw instanceof Boolean b) {
            return b;
        }
        if (raw instanceof String s) {
            return "true".equalsIgnoreCase(s.trim());
        }
        return false;
    }

    private record HeaderInfo(String alg, String kid) {}
}
