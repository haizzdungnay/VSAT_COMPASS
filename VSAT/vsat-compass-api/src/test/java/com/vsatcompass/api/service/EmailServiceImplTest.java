package com.vsatcompass.api.service;

import com.sun.net.httpserver.HttpServer;
import com.vsatcompass.api.config.EmailProperties;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.impl.EmailServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("EmailServiceImpl - AUTH-1 Resend & log providers")
class EmailServiceImplTest {

    private HttpServer resendMockServer;

    @AfterEach
    void tearDown() {
        if (resendMockServer != null) {
            resendMockServer.stop(0);
        }
    }

    @Test
    @DisplayName("resend provider posts Bearer JSON payload with escaped HTML name")
    void sendViaResend_postsEscapedPayload() throws Exception {
        AtomicReference<String> authHeader = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicInteger statusCode = new AtomicInteger(200);

        resendMockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        resendMockServer.createContext("/emails", exchange -> {
            authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"id\":\"re_123\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode.get(), resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        resendMockServer.start();

        EmailProperties props = new EmailProperties();
        props.setProvider("resend");
        props.setFrom("V-SAT <no-reply@vsatcompass.vn>");
        props.setFrontendBaseUrl("https://vsatcompass.vn");
        props.getResend().setApiKey("re_test_secret_key");
        props.getResend().setBaseUrl("http://127.0.0.1:" + resendMockServer.getAddress().getPort());

        EmailServiceImpl service = new EmailServiceImpl(props);
        service.sendEmailVerificationOtp("student@vsat.com", "<script>alert(1)</script>", "123456", 15);

        assertThat(authHeader.get()).isEqualTo("Bearer re_test_secret_key");
        assertThat(requestBody.get()).contains("student@vsat.com");
        assertThat(requestBody.get()).contains("123456");
        assertThat(requestBody.get()).doesNotContain("<script>alert(1)</script>");
        assertThat(requestBody.get()).contains("&lt;script&gt;");

        statusCode.set(500);
        assertThatThrownBy(() -> service.sendPasswordReset("student@vsat.com", "User", "tok", 15))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("resend without API key throws 503 and log provider dispatches cleanly")
    void sendViaResendMissingKeyThrows503_andLogWorks() {
        EmailProperties props = new EmailProperties();
        props.setProvider("resend");
        props.getResend().setApiKey("");

        EmailServiceImpl resendMissing = new EmailServiceImpl(props);
        assertThatThrownBy(() -> resendMissing.sendEmailVerificationOtp("a@b.com", "A", "123456", 15))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        props.setProvider("log");
        props.setLogSensitiveCodes(false);
        EmailServiceImpl logService = new EmailServiceImpl(props);
        logService.sendPasswordReset("a@b.com", "A", "reset-tok", 15);
    }
}
