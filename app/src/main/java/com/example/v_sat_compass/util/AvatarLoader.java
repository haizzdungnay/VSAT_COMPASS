package com.example.v_sat_compass.util;

import android.content.Context;
import android.net.Uri;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.example.v_sat_compass.R;
import com.example.v_sat_compass.data.api.ApiClient;

/**
 * Loads user avatars properly:
 * - Uses Glide for remote http(s):// and relative /api/v1/ or /uploads/ URLs.
 * - Uses setImageURI for local content:// or file:// URIs.
 */
public final class AvatarLoader {

    private AvatarLoader() {}

    public static void load(Context context, ImageView imageView, String avatarUrl) {
        if (context == null || imageView == null || avatarUrl == null) return;
        String trimmed = avatarUrl.trim();
        if (trimmed.isEmpty()) return;

        if (isRemoteOrRelativeUrl(trimmed)) {
            String resolved = resolveUrl(trimmed);
            Glide.with(context)
                    .load(resolved)
                    .dontAnimate()
                    .placeholder(R.drawable.ic_avatar_placeholder)
                    .error(R.drawable.ic_avatar_placeholder)
                    .into(imageView);
            return;
        }

        try {
            imageView.setImageURI(Uri.parse(trimmed));
        } catch (Exception ignored) {
            imageView.setImageResource(R.drawable.ic_avatar_placeholder);
        }
    }

    /**
     * Loads a question, passage, option, or QR media image via Glide, resolving relative
     * {@code /api/v1/media/...} paths against {@link ApiClient#getCurrentBaseUrl()}.
     */
    public static void loadMediaImage(Context context, ImageView imageView, String imageUrl) {
        if (context == null || imageView == null) return;
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            imageView.setVisibility(android.view.View.GONE);
            return;
        }
        String trimmed = imageUrl.trim();
        imageView.setVisibility(android.view.View.VISIBLE);
        if (isRemoteOrRelativeUrl(trimmed)) {
            Glide.with(context)
                    .load(resolveUrl(trimmed))
                    .fitCenter()
                    .into(imageView);
            return;
        }
        try {
            imageView.setImageURI(Uri.parse(trimmed));
        } catch (Exception ignored) {
            imageView.setVisibility(android.view.View.GONE);
        }
    }

    public static boolean isRemoteOrRelativeUrl(String url) {
        if (url == null) return false;
        String lower = url.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("http://")
                || lower.startsWith("https://")
                || lower.startsWith("/");
    }

    public static String resolveUrl(String url) {
        if (url == null) return "";
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed;
        }
        String base = ApiClient.getCurrentBaseUrl();
        if (base == null || base.isEmpty()) {
            return trimmed;
        }
        if (trimmed.startsWith("/api/v1/")) {
            int idx = base.indexOf("/api/v1/");
            String origin = idx > 0 ? base.substring(0, idx) : base.replaceAll("/+$", "");
            return origin + trimmed;
        }
        if (trimmed.startsWith("/")) {
            int schemeEnd = base.indexOf("://");
            int pathStart = schemeEnd > 0 ? base.indexOf('/', schemeEnd + 3) : -1;
            String origin = pathStart > 0 ? base.substring(0, pathStart) : base.replaceAll("/+$", "");
            return origin + trimmed;
        }
        return base + trimmed;
    }
}
