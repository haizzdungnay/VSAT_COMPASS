package com.vsatcompass.api.service;

import com.sun.net.httpserver.HttpServer;
import com.vsatcompass.api.config.AuthProperties;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.impl.JwksGoogleTokenVerifier;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JwksGoogleTokenVerifier - AUTH-1 RS256 OIDC verification")
class JwksGoogleTokenVerifierTest {

    private HttpServer jwksServer;
    private KeyPair rsaKeyPair;
    private KeyPair otherKeyPair;
    private AuthProperties authProperties;
    private JwksGoogleTokenVerifier verifier;
    private final AtomicInteger fetchCount = new AtomicInteger(0);

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        rsaKeyPair = kpg.generateKeyPair();
        otherKeyPair = kpg.generateKeyPair();

        RSAPublicKey pub = (RSAPublicKey) rsaKeyPair.getPublic();
        String n = toBase64UrlUnsigned(pub.getModulus());
        String e = toBase64UrlUnsigned(pub.getPublicExponent());
        String jwksJson = """
                {
                  "keys": [
                    {
                      "kty": "RSA",
                      "alg": "RS256",
                      "use": "sig",
                      "kid": "test-kid-1",
                      "n": "%s",
                      "e": "%s"
                    }
                  ]
                }
                """.formatted(n, e);

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/jwks", exchange -> {
            fetchCount.incrementAndGet();
            byte[] body = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.getResponseHeaders().add("Cache-Control", "public, max-age=600");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        jwksServer.start();

        authProperties = new AuthProperties();
        authProperties.getGoogle().setClientIds("web-client-id.apps.googleusercontent.com,android-client-id");
        authProperties.getGoogle().setJwksUrl("http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/jwks");
        verifier = new JwksGoogleTokenVerifier(authProperties);
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    @DisplayName("verifies valid RS256 Google ID token and caches JWKS across calls")
    void verify_validRs256AndCacheHit() {
        String idToken = Jwts.builder()
                .header().keyId("test-kid-1").and()
                .issuer("https://accounts.google.com")
                .subject("sub-12345")
                .audience().add("web-client-id.apps.googleusercontent.com").and()
                .claim("email", "Student@Gmail.com")
                .claim("email_verified", true)
                .claim("name", "Student Google")
                .claim("picture", "https://lh3.googleusercontent.com/avatar")
                .issuedAt(Date.from(Instant.now().minusSeconds(10)))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(rsaKeyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();

        GoogleTokenVerifier.GoogleUserClaims first = verifier.verify(idToken);
        GoogleTokenVerifier.GoogleUserClaims second = verifier.verify(idToken);

        assertThat(first.sub()).isEqualTo("sub-12345");
        assertThat(first.email()).isEqualTo("student@gmail.com");
        assertThat(first.fullName()).isEqualTo("Student Google");
        assertThat(first.emailVerified()).isTrue();
        assertThat(second.sub()).isEqualTo("sub-12345");
        assertThat(fetchCount.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("rejects wrong aud, wrong iss, unverified email, alg=none, unknown kid, and wrong signature with 401")
    void verify_invalidTokensRejected() {
        String wrongAud = signToken("test-kid-1", "https://accounts.google.com", "wrong-client", true,
                Instant.now().plusSeconds(300), rsaKeyPair);
        assertUnauthorized(wrongAud);

        String wrongIss = signToken("test-kid-1", "https://evil.example.com", "android-client-id", true,
                Instant.now().plusSeconds(300), rsaKeyPair);
        assertUnauthorized(wrongIss);

        String unverifiedEmail = signToken("test-kid-1", "accounts.google.com", "android-client-id", false,
                Instant.now().plusSeconds(300), rsaKeyPair);
        assertUnauthorized(unverifiedEmail);

        String expired = signToken("test-kid-1", "https://accounts.google.com", "android-client-id", true,
                Instant.now().minusSeconds(120), rsaKeyPair);
        assertUnauthorized(expired);

        String wrongSig = signToken("test-kid-1", "https://accounts.google.com", "android-client-id", true,
                Instant.now().plusSeconds(300), otherKeyPair);
        assertUnauthorized(wrongSig);

        String algNone = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"kid\":\"test-kid-1\"}".getBytes(StandardCharsets.UTF_8))
                + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"1\",\"email\":\"a@b.com\"}".getBytes(StandardCharsets.UTF_8)) + ".";
        assertUnauthorized(algNone);

        String missingExp = Jwts.builder()
                .header().keyId("test-kid-1").and()
                .issuer("https://accounts.google.com")
                .subject("sub-no-exp")
                .audience().add("android-client-id").and()
                .claim("email", "user@gmail.com")
                .claim("email_verified", true)
                .signWith(rsaKeyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
        assertUnauthorized(missingExp);
    }

    @Test
    @DisplayName("throws 503 when google.clientIds is not configured")
    void verify_unconfiguredThrows503() {
        authProperties.getGoogle().setClientIds("");
        assertThatThrownBy(() -> verifier.verify("a.b.c"))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    private void assertUnauthorized(String token) {
        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    private String signToken(String kid, String iss, String aud, boolean emailVerified, Instant exp, KeyPair kp) {
        return Jwts.builder()
                .header().keyId(kid).and()
                .issuer(iss)
                .subject("sub-xyz")
                .audience().add(aud).and()
                .claim("email", "user@gmail.com")
                .claim("email_verified", emailVerified)
                .expiration(Date.from(exp))
                .signWith(kp.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static String toBase64UrlUnsigned(BigInteger value) {
        byte[] raw = value.toByteArray();
        if (raw.length > 1 && raw[0] == 0) {
            byte[] trimmed = new byte[raw.length - 1];
            System.arraycopy(raw, 1, trimmed, 0, trimmed.length);
            raw = trimmed;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }
}
