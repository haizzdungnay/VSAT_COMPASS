package com.vsatcompass.api.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsatcompass.api.config.EmailProperties;
import com.vsatcompass.api.exception.AppException;
import com.vsatcompass.api.service.EmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);
    private static final ObjectMapper DEFAULT_OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();

    private final EmailProperties emailProperties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT)
            .build();

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired(required = false)
    private ObjectMapper objectMapper;

    @Override
    public void sendPasswordReset(String toEmail, String fullName, String resetToken, int ttlMinutes) {
        String safeName = escapeHtml(isBlank(fullName) ? "bạn" : fullName.trim());
        String baseUrl = trimTrailingSlash(emailProperties.getFrontendBaseUrl());
        String resetUrl = baseUrl + "/reset-password?token=" + URLEncoder.encode(resetToken, StandardCharsets.UTF_8);
        String subject = "[V-SAT Compass] Đặt lại mật khẩu tài khoản";
        String html = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:0 auto;line-height:1.6;color:#111827;">
                  <h2 style="color:#1e3a8a;">Đặt lại mật khẩu V-SAT Compass</h2>
                  <p>Xin chào %s,</p>
                  <p>Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn. Nhấn vào nút bên dưới để tiếp tục (có hiệu lực trong <strong>%d phút</strong>):</p>
                  <p style="margin:24px 0;">
                    <a href="%s" style="background:#2563eb;color:#ffffff;padding:12px 20px;border-radius:8px;text-decoration:none;font-weight:bold;">
                      Đặt lại mật khẩu
                    </a>
                  </p>
                  <p>Hoặc dán mã token sau vào ứng dụng:</p>
                  <p style="background:#f3f4f6;padding:10px 14px;border-radius:6px;font-family:monospace;word-break:break-all;">%s</p>
                  <p style="color:#6b7280;font-size:13px;">Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email. Mật khẩu của bạn vẫn an toàn.</p>
                </div>
                """.formatted(safeName, ttlMinutes, escapeHtml(resetUrl), escapeHtml(resetToken));

        dispatch(toEmail, subject, html, resetToken);
    }

    @Override
    public void sendEmailVerificationOtp(String toEmail, String fullName, String otpCode, int ttlMinutes) {
        String safeName = escapeHtml(isBlank(fullName) ? "bạn" : fullName.trim());
        String subject = "[V-SAT Compass] Mã xác thực email (OTP)";
        String html = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:0 auto;line-height:1.6;color:#111827;">
                  <h2 style="color:#1e3a8a;">Xác thực địa chỉ email</h2>
                  <p>Xin chào %s,</p>
                  <p>Mã OTP xác thực email V-SAT Compass của bạn là (có hiệu lực trong <strong>%d phút</strong>):</p>
                  <div style="font-size:28px;font-weight:bold;letter-spacing:6px;background:#eff6ff;color:#1d4ed8;padding:14px 20px;border-radius:8px;text-align:center;margin:20px 0;">
                    %s
                  </div>
                  <p style="color:#6b7280;font-size:13px;">Không chia sẻ mã này cho bất kỳ ai.</p>
                </div>
                """.formatted(safeName, ttlMinutes, escapeHtml(otpCode));

        dispatch(toEmail, subject, html, otpCode);
    }

    private void dispatch(String toEmail, String subject, String htmlBody, String sensitiveValue) {
        String provider = isBlank(emailProperties.getProvider())
                ? "log"
                : emailProperties.getProvider().trim().toLowerCase(Locale.ROOT);
        switch (provider) {
            case "resend" -> sendViaResend(toEmail, subject, htmlBody);
            case "smtp" -> sendViaSmtp(toEmail, subject, htmlBody);
            case "log" -> {
                if (emailProperties.isLogSensitiveCodes()) {
                    log.info("[EMAIL:LOG] to={} subject=\"{}\" secret={}", maskEmail(toEmail), subject, sensitiveValue);
                } else {
                    log.info("[EMAIL:LOG] to={} subject=\"{}\" dispatched", maskEmail(toEmail), subject);
                }
            }
            default -> throw AppException.serviceUnavailable("Unsupported email provider: " + provider);
        }
    }

    private void sendViaResend(String toEmail, String subject, String htmlBody) {
        EmailProperties.Resend resend = emailProperties.getResend();
        if (resend == null || isBlank(resend.getApiKey())) {
            throw AppException.serviceUnavailable("Dịch vụ email (Resend) chưa được cấu hình");
        }
        String baseUrl = trimTrailingSlash(isBlank(resend.getBaseUrl()) ? "https://api.resend.com" : resend.getBaseUrl());
        try {
            ObjectMapper mapper = objectMapper != null ? objectMapper : DEFAULT_OBJECT_MAPPER;
            String jsonBody = mapper.writeValueAsString(Map.of(
                    "from", emailProperties.getFrom(),
                    "to", List.of(toEmail),
                    "subject", subject,
                    "html", htmlBody
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/emails"))
                    .timeout(HTTP_TIMEOUT)
                    .header("Authorization", "Bearer " + resend.getApiKey().trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Resend email delivery failed status={} to={} body={}",
                        response.statusCode(), maskEmail(toEmail), truncate(response.body(), 300));
                throw AppException.serviceUnavailable("Không thể gửi email xác thực lúc này");
            }
            log.info("Sent email via Resend to={} subject=\"{}\"", maskEmail(toEmail), subject);
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Resend HTTP error sending to={}: {}", maskEmail(toEmail), ex.getMessage());
            throw AppException.serviceUnavailable("Không thể kết nối dịch vụ email");
        }
    }

    private void sendViaSmtp(String toEmail, String subject, String htmlBody) {
        if (mailSender == null) {
            throw AppException.serviceUnavailable("Dịch vụ SMTP chưa được cấu hình");
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(emailProperties.getFrom());
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
            log.info("Sent email via SMTP to={} subject=\"{}\"", maskEmail(toEmail), subject);
        } catch (MessagingException | MailException ex) {
            log.error("SMTP email delivery failed to={}: {}", maskEmail(toEmail), ex.getMessage());
            throw AppException.serviceUnavailable("Không thể gửi email qua SMTP lúc này");
        }
    }

    static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String maskEmail(String email) {
        if (isBlank(email)) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.charAt(0) + "***" + email.substring(at - 1);
    }

    private static String trimTrailingSlash(String url) {
        if (isBlank(url)) {
            return "";
        }
        return url.trim().replaceAll("/+$", "");
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
