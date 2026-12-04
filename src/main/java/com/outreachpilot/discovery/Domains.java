package com.outreachpilot.discovery;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Normalise any URL to a root domain, or null when it is a directory/social site. */
public final class Domains {

    private static final Set<String> BLOCKED = Set.of(
            "linkedin.com", "facebook.com", "twitter.com", "x.com", "instagram.com",
            "youtube.com", "glassdoor.com", "indeed.com", "naukri.com", "crunchbase.com",
            "wikipedia.org", "medium.com", "quora.com", "reddit.com", "justdial.com",
            "clutch.co", "g2.com", "ambitionbox.com", "moneycontrol.com", "yourstory.com",
            "economictimes.indiatimes.com");

    /** Second-level labels that are part of the public suffix. */
    private static final Set<String> MULTI_PART = Set.of(
            "co.in", "co.uk", "org.uk", "ac.in", "edu.in", "gov.in", "net.in",
            "com.au", "net.au", "co.nz", "co.jp", "com.sg", "com.br", "com.mx", "co.za");

    private Domains() {
    }

    public static String rootDomain(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            host = host.replaceFirst("^www\\.", "").toLowerCase(Locale.ROOT);
            String[] parts = host.split("\\.");
            if (parts.length < 2) {
                return null;
            }
            String lastTwo = parts[parts.length - 2] + "." + parts[parts.length - 1];
            String root = MULTI_PART.contains(lastTwo) && parts.length > 2
                    ? parts[parts.length - 3] + "." + lastTwo
                    : lastTwo;
            return BLOCKED.contains(root) ? null : root;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Use the page title when it looks like a company name, else the domain label. */
    public static String guessName(String title, String domain) {
        String cleaned = (title == null ? "" : title)
                .split("[|\\-\u2013:\u2022]")[0]
                .trim();
        if (cleaned.length() >= 2 && cleaned.length() <= 60) {
            return cleaned;
        }
        String label = domain.split("\\.")[0];
        return label.isEmpty() ? domain : label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
    }
}
