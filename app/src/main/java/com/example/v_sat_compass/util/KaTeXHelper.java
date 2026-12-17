package com.example.v_sat_compass.util;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KaTeXHelper {

    public static final String LIGHT_TEXT_HEX = "#111827";
    public static final String DARK_TEXT_HEX = "#F1F5F9";
    private static final Pattern MATH_BLOCK_PATTERN = Pattern.compile(
            "(\\$\\$[\\s\\S]*?\\$\\$|\\\\\\[[\\s\\S]*?\\\\\\]|\\\\\\([\\s\\S]*?\\\\\\)|\\$[^$\\n]+?\\$)"
    );
    private static final Pattern BOLD_PATTERN = Pattern.compile("\\*\\*([^*\\n]+?)\\*\\*");
    private static final Pattern ITALIC_PATTERN = Pattern.compile("(?<!\\*)\\*([^*\\n]+?)\\*(?!\\*)");

    private KaTeXHelper() {}

    public static boolean containsMath(String text) {
        if (text == null || text.isEmpty()) return false;
        return text.contains("$")
                || text.contains("\\[")
                || text.contains("\\(")
                || text.contains("\\frac")
                || text.contains("\\sqrt");
    }

    public static boolean containsRichText(String text) {
        if (text == null || text.isEmpty()) return false;
        return containsMath(text) || text.contains("**");
    }

    public static boolean isDarkMode(Context context) {
        if (context == null || context.getResources() == null
                || context.getResources().getConfiguration() == null) {
            return false;
        }
        int nightModeFlags = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    public static String escapeHtmlOnly(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    public static String escapeForHtml(String text) {
        return escapeHtmlOnly(text).replace("\n", "<br>");
    }

    private static final String MATH_PLACEHOLDER_PREFIX = "\uE000VSAT_MATH_";
    private static final String MATH_PLACEHOLDER_SUFFIX = "\uE001";

    public static String formatRichBodyHtml(String rawText) {
        if (rawText == null || rawText.isEmpty()) return "";
        Matcher matcher = MATH_BLOCK_PATTERN.matcher(rawText);
        List<String> mathBlocks = new ArrayList<>();
        StringBuilder protectedText = new StringBuilder();
        int lastEnd = 0;
        while (matcher.find()) {
            protectedText.append(rawText, lastEnd, matcher.start());
            int idx = mathBlocks.size();
            // Preserve newlines inside math delimiters so KaTeX auto-render parses \[...\] and $$...$$ cleanly
            mathBlocks.add(escapeHtmlOnly(matcher.group(1)));
            protectedText.append(MATH_PLACEHOLDER_PREFIX).append(idx).append(MATH_PLACEHOLDER_SUFFIX);
            lastEnd = matcher.end();
        }
        protectedText.append(rawText.substring(lastEnd));

        String html = formatNonMathMarkdown(protectedText.toString());
        for (int i = 0; i < mathBlocks.size(); i++) {
            html = html.replace(MATH_PLACEHOLDER_PREFIX + i + MATH_PLACEHOLDER_SUFFIX, mathBlocks.get(i));
        }
        return html;
    }

    private static String formatNonMathMarkdown(String segment) {
        if (segment == null || segment.isEmpty()) return "";
        String[] lines = segment.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) sb.append("<br>");
            String line = lines[i];
            String trimmed = line.trim();
            boolean isBullet = trimmed.startsWith("- ") || trimmed.startsWith("* ");
            String escaped = escapeHtmlOnly(isBullet ? trimmed.substring(2) : line);
            escaped = BOLD_PATTERN.matcher(escaped).replaceAll("<strong>$1</strong>");
            escaped = ITALIC_PATTERN.matcher(escaped).replaceAll("<em>$1</em>");
            if (isBullet) {
                sb.append("<span class=\"bullet-item\">&#8226; ").append(escaped).append("</span>");
            } else {
                sb.append(escaped);
            }
        }
        return sb.toString();
    }

    public static String buildKaTeXHtml(String rawText) {
        return buildKaTeXHtml(rawText, false);
    }

    public static String buildKaTeXHtml(String rawText, Context context) {
        return buildKaTeXHtml(rawText, isDarkMode(context));
    }

    public static String buildKaTeXHtml(String rawText, boolean darkMode) {
        String body = formatRichBodyHtml(rawText);
        String textColor = darkMode ? DARK_TEXT_HEX : LIGHT_TEXT_HEX;
        String colorScheme = darkMode ? "dark" : "light dark";
        return "<!DOCTYPE html>"
                + "<html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">"
                + "<meta name=\"color-scheme\" content=\"" + colorScheme + "\">"
                + "<link rel=\"stylesheet\" href=\"file:///android_asset/katex/katex.min.css\">"
                + "<script src=\"file:///android_asset/katex/katex.min.js\"></script>"
                + "<script src=\"file:///android_asset/katex/auto-render.min.js\"></script>"
                + "<style>"
                + "html, body { background: transparent; margin: 0; padding: 0; max-width: 100%; box-sizing: border-box; }"
                + "body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; font-size: 15px; line-height: 1.6; color: " + textColor + "; word-wrap: break-word; overflow-wrap: break-word; }"
                + "#math-content { max-width: 100%; overflow-x: auto; }"
                + ".bullet-item { display: inline-block; padding-left: 6px; }"
                + ".katex { font-size: 1.02em; }"
                + (darkMode ? "" : "@media (prefers-color-scheme: dark) { body { color: " + DARK_TEXT_HEX + "; } }")
                + ".katex-display { margin: 8px 0; max-width: 100%; overflow-x: auto; overflow-y: hidden; }"
                + "</style></head><body>"
                + "<div id=\"math-content\">" + body + "</div>"
                + "<script>"
                + "document.addEventListener('DOMContentLoaded', function() {"
                + "  renderMathInElement(document.getElementById('math-content'), {"
                + "    delimiters: ["
                + "      {left: '$$', right: '$$', display: true},"
                + "      {left: '$', right: '$', display: false},"
                + "      {left: '\\\\[', right: '\\\\]', display: true},"
                + "      {left: '\\\\(', right: '\\\\)', display: false}"
                + "    ],"
                + "    trust: false,"
                + "    throwOnError: false"
                + "  });"
                + "});"
                + "</script></body></html>";
    }

    public static void renderOrText(WebView webView, TextView textView, String text) {
        if (textView == null) return;
        if (webView != null && containsRichText(text)) {
            textView.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            renderMath(webView, text);
        } else {
            if (webView != null) {
                webView.setVisibility(View.GONE);
            }
            textView.setVisibility(View.VISIBLE);
            textView.setText(text != null ? text : "");
        }
    }

    public static void renderMath(WebView webView, String rawText) {
        if (webView == null) return;
        renderMath(webView, rawText, isDarkMode(webView.getContext()));
    }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    public static void renderMath(WebView webView, String rawText, boolean darkMode) {
        if (webView == null) return;
        webView.setBackgroundColor(Color.TRANSPARENT);
        android.webkit.WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setDomStorageEnabled(false);
        settings.setDatabaseEnabled(false);
        String html = buildKaTeXHtml(rawText, darkMode);
        webView.loadDataWithBaseURL("file:///android_asset/katex/", html, "text/html", "UTF-8", null);
    }

    /**
     * Builds either a compact KaTeX WebView (when LaTeX math is detected) or a plain TextView
     * for answer options / statements. When clickableParent is provided, taps on the WebView
     * are forwarded cleanly to clickableParent.performClick().
     */
    @SuppressLint("ClickableViewAccessibility")
    public static View createOptionContentView(
            Context context,
            String text,
            int textSizeSp,
            int textColor,
            View clickableParent
    ) {
        String safeText = text != null ? text : "";
        if (containsMath(safeText)) {
            WebView webView = new WebView(context);
            webView.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            webView.setHorizontalScrollBarEnabled(false);
            webView.setVerticalScrollBarEnabled(false);
            webView.setClickable(false);
            webView.setFocusable(false);
            if (clickableParent != null) {
                webView.setOnTouchListener((v, event) -> {
                    if (event.getAction() == MotionEvent.ACTION_UP) {
                        clickableParent.performClick();
                    }
                    return true;
                });
            }
            renderMath(webView, safeText);
            return webView;
        }
        TextView tv = new TextView(context);
        tv.setText(safeText);
        tv.setTextSize(textSizeSp);
        tv.setTextColor(textColor);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return tv;
    }

    /**
     * Safely stops, clears, detaches, and destroys a {@link WebView} to prevent memory leaks.
     */
    public static void destroyWebView(WebView webView) {
        if (webView == null) return;
        webView.stopLoading();
        webView.setOnTouchListener(null);
        webView.setWebChromeClient(null);
        webView.setWebViewClient(new WebViewClient());
        webView.loadUrl("about:blank");
        webView.clearHistory();
        webView.removeAllViews();
        ViewParent parent = webView.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(webView);
        }
        webView.destroy();
    }

    /**
     * Recursively locates and destroys all child {@link WebView} instances inside {@code container}.
     */
    public static void destroyChildWebViews(ViewGroup container) {
        if (container == null) return;
        List<WebView> found = new ArrayList<>();
        collectWebViews(container, found);
        for (WebView webView : found) {
            destroyWebView(webView);
        }
    }

    private static void collectWebViews(ViewGroup group, List<WebView> out) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof WebView) {
                out.add((WebView) child);
            } else if (child instanceof ViewGroup) {
                collectWebViews((ViewGroup) child, out);
            }
        }
    }
}
