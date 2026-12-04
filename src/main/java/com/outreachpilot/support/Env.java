package com.outreachpilot.support;

import java.util.Arrays;
import java.util.List;

/** Configuration, read from the environment only. Nothing here reaches the browser. */
public final class Env {

    private Env() {
    }

    public static String get(String key, String fallback) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            value = System.getProperty(key);
        }
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** Demo mode is on unless explicitly turned off. Safer default for a portfolio demo. */
    public static boolean isDemoMode() {
        return !"false".equalsIgnoreCase(get("DEMO_MODE", ""));
    }

    public static int dailySendCap() {
        try {
            int n = Integer.parseInt(get("DAILY_SEND_CAP", "15"));
            return n > 0 ? n : 15;
        } catch (NumberFormatException e) {
            return 15;
        }
    }

    public static List<String> testAllowlist() {
        String raw = get("TEST_ALLOWLIST", "");
        if (raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .map(s -> s.toLowerCase(java.util.Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public static String senderName() {
        return get("SENDER_NAME", "Your Name");
    }

    public static String senderEmail() {
        return get("SENDER_EMAIL", "you@example.com");
    }

    public static String appBaseUrl() {
        String url = get("APP_BASE_URL", "http://localhost:8080");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public static boolean hasSearchApi() {
        return !get("SEARCH_API_KEY", "").isEmpty() && !get("SEARCH_API_URL", "").isEmpty();
    }

    /** "grok" for an xAI key, "groq" for a Groq key, empty when neither is set. */
    public static String aiProvider() {
        if (!get("XAI_API_KEY", "").isEmpty()) {
            return "grok";
        }
        if (!get("GROQ_API_KEY", "").isEmpty()) {
            return "groq";
        }
        return "";
    }

    public static boolean hasGrok() {
        return !aiProvider().isEmpty();
    }

    public static boolean hasGmail() {
        return !get("GOOGLE_CLIENT_ID", "").isEmpty()
                && !get("GOOGLE_CLIENT_SECRET", "").isEmpty()
                && !get("GOOGLE_REFRESH_TOKEN", "").isEmpty();
    }

    public static String cronSecret() {
        return get("CRON_SECRET", "");
    }

    public static String unsubscribeSecret() {
        String secret = get("UNSUBSCRIBE_SECRET", "");
        if (secret.isEmpty()) {
            throw new ApiException("unsubscribe_not_configured", "UNSUBSCRIBE_SECRET is not set", 500);
        }
        return secret;
    }
}
