package com.vsatcompass.api.service.media;

import com.vsatcompass.api.config.MediaProperties;
import com.vsatcompass.api.exception.AppException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class MediaUrlValidator {

    private static final int MAX_URL_LENGTH = 500;
    private static final Pattern SAFE_LOCAL_PATH_PATTERN = Pattern.compile("^[a-zA-Z0-9/_\\-.]+$");
    private static final Pattern AUDIO_OBJECT_KEY_PATTERN = Pattern.compile("^audio/[a-zA-Z0-9/_\\-]+\\.mp3$");
    private static final Pattern IPV4_LIKE_PATTERN = Pattern.compile("^[0-9.]+$");
    private static final Pattern STRICT_IPV4_PATTERN = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    private final MediaProperties mediaProperties;

    public static MediaUrlValidator defaultValidator() {
        return new MediaUrlValidator(new MediaProperties());
    }

    public String validateAndNormalizeMediaUrl(String rawUrl, String fieldName) {
        return validateAndNormalizeUrl(rawUrl, fieldName, false);
    }

    public String validateAndNormalizeAvatarUrl(String rawUrl) {
        return validateAndNormalizeUrl(rawUrl, "avatarUrl", true);
    }

    public String validateAndNormalizeAudioObjectKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() > MAX_URL_LENGTH
                || trimmed.contains("..")
                || trimmed.contains("\\")
                || !AUDIO_OBJECT_KEY_PATTERN.matcher(trimmed).matches()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    "audioObjectKey không hợp lệ");
        }
        return trimmed;
    }

    private String validateAndNormalizeUrl(String rawUrl, String fieldName, boolean includeAvatarHosts) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }

        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " vượt quá độ dài tối đa 500 ký tự");
        }
        if (containsControlOrWhitespace(trimmed)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " chứa ký tự không hợp lệ");
        }

        if (isAllowedLocalRelativeUrl(trimmed)) {
            return trimmed;
        }

        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " không đúng định dạng URL hợp lệ");
        }

        if (uri.getRawUserInfo() != null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " không được chứa thông tin xác thực trong URL");
        }

        String scheme = uri.getScheme();
        if (scheme == null || !"https".equalsIgnoreCase(scheme)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " chỉ chấp nhận giao thức https://");
        }

        String rawHost = uri.getHost();
        if (rawHost == null || rawHost.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " thiếu tên miền hợp lệ");
        }

        String host = normalizeHost(rawHost);
        if (isBlockedHostOrIp(host)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " trỏ tới địa chỉ nội bộ hoặc không được phép");
        }

        Set<String> allowedHosts = buildEffectiveAllowedHosts(includeAvatarHosts);
        if (!allowedHosts.isEmpty() && !matchesAllowedHost(host, allowedHosts)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MEDIA_URL_NOT_ALLOWED",
                    fieldName + " không nằm trong danh sách domain media được phép");
        }

        return trimmed;
    }

    private boolean isAllowedLocalRelativeUrl(String trimmed) {
        String provider = mediaProperties.getStorage() != null
                ? mediaProperties.getStorage().getProvider()
                : "local";
        if (!"local".equalsIgnoreCase(provider)) {
            return false;
        }
        String prefix = mediaProperties.getStorage().getLocalPublicBaseUrl();
        if (prefix == null || prefix.isBlank()) {
            prefix = "/api/v1/media/public";
        }
        String normalizedPrefix = prefix.endsWith("/") ? prefix : prefix + "/";
        if (!trimmed.startsWith(normalizedPrefix) || trimmed.length() <= normalizedPrefix.length()) {
            return false;
        }
        String remainder = trimmed.substring(normalizedPrefix.length());
        return !trimmed.contains("..")
                && !trimmed.contains("\\")
                && !trimmed.contains("?")
                && !trimmed.contains("#")
                && SAFE_LOCAL_PATH_PATTERN.matcher(remainder).matches();
    }

    private Set<String> buildEffectiveAllowedHosts(boolean includeAvatarHosts) {
        Set<String> hosts = new LinkedHashSet<>();
        addCommaSeparatedHosts(hosts, mediaProperties.getAllowedUrlHosts());

        if (mediaProperties.getStorage() != null && mediaProperties.getStorage().getS3() != null) {
            String s3PublicBaseUrl = mediaProperties.getStorage().getS3().getPublicBaseUrl();
            if (s3PublicBaseUrl != null && !s3PublicBaseUrl.isBlank()) {
                try {
                    URI baseUri = URI.create(s3PublicBaseUrl.trim());
                    if (baseUri.getHost() != null && !baseUri.getHost().isBlank()) {
                        hosts.add(normalizeHost(baseUri.getHost()));
                    }
                } catch (IllegalArgumentException ignored) {
                    // Ignore malformed S3 base URL during allowlist extraction
                }
            }
        }

        // Apply avatar host additions only when a base allowlist is enforced.
        if (includeAvatarHosts && !hosts.isEmpty()) {
            addCommaSeparatedHosts(hosts, mediaProperties.getAvatarAllowedUrlHosts());
        }
        return hosts;
    }

    private void addCommaSeparatedHosts(Set<String> target, String rawCsv) {
        if (rawCsv == null || rawCsv.isBlank()) {
            return;
        }
        for (String item : rawCsv.split(",")) {
            String normalized = normalizeHost(item);
            if (!normalized.isBlank()) {
                target.add(normalized);
            }
        }
    }

    private boolean matchesAllowedHost(String host, Set<String> allowedHosts) {
        for (String entry : allowedHosts) {
            if (entry.startsWith(".")) {
                if (host.endsWith(entry) || host.equals(entry.substring(1))) {
                    return true;
                }
            } else if (host.equals(entry) || host.endsWith("." + entry)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeHost(String host) {
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h;
    }

    private boolean containsControlOrWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                return true;
            }
        }
        return false;
    }

    private boolean isBlockedHostOrIp(String host) {
        if ("localhost".equals(host)
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || "metadata.google.internal".equals(host)) {
            return true;
        }

        if (host.contains(":")) {
            return isBlockedIpv6Literal(host);
        }

        if (IPV4_LIKE_PATTERN.matcher(host).matches() || host.startsWith("0x")) {
            return isBlockedIpv4Literal(host);
        }

        return false;
    }

    private boolean isBlockedIpv4Literal(String host) {
        var m = STRICT_IPV4_PATTERN.matcher(host);
        if (!m.matches()) {
            // Reject integer/octal/hex/short IPv4 obfuscation forms
            return true;
        }
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            int val = Integer.parseInt(m.group(i + 1));
            if (val < 0 || val > 255) {
                return true;
            }
            octets[i] = val;
        }
        int b0 = octets[0];
        int b1 = octets[1];

        // 0.0.0.0/8 (unspecified), 10.0.0.0/8 (private), 127.0.0.0/8 (loopback)
        if (b0 == 0 || b0 == 10 || b0 == 127) {
            return true;
        }
        // 100.64.0.0/10 (CGNAT / Tailscale)
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return true;
        }
        // 169.254.0.0/16 (link-local / cloud metadata)
        if (b0 == 169 && b1 == 254) {
            return true;
        }
        // 172.16.0.0/12 (private)
        if (b0 == 172 && b1 >= 16 && b1 <= 31) {
            return true;
        }
        // 192.168.0.0/16 (private)
        if (b0 == 192 && b1 == 168) {
            return true;
        }
        // 224.0.0.0/4 (multicast) and 240.0.0.0/4 (reserved/broadcast)
        return b0 >= 224;
    }

    private boolean isBlockedIpv6Literal(String host) {
        try {
            InetAddress addr = InetAddress.getByName(host);
            if (addr.isAnyLocalAddress()
                    || addr.isLoopbackAddress()
                    || addr.isLinkLocalAddress()
                    || addr.isSiteLocalAddress()
                    || addr.isMulticastAddress()) {
                return true;
            }
            byte[] bytes = addr.getAddress();
            return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
        } catch (UnknownHostException ex) {
            return true;
        }
    }
}
