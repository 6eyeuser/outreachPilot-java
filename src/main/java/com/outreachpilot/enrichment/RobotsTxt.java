package com.outreachpilot.enrichment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A small robots.txt reader: enough for the rules this app obeys (user-agent groups,
 * Allow and Disallow prefixes, longest match wins). It is deliberately conservative.
 */
final class RobotsTxt {

    private record Rule(boolean allow, String path) {
    }

    private final List<Rule> rules = new ArrayList<>();

    static RobotsTxt parse(String body) {
        RobotsTxt robots = new RobotsTxt();
        boolean applies = false;
        boolean sawGroup = false;

        for (String rawLine : body.split("\\R")) {
            String line = rawLine;
            int hash = line.indexOf('#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(colon + 1).trim();

            switch (key) {
                case "user-agent" -> {
                    if (sawGroup) {
                        applies = false;
                    }
                    String agent = value.toLowerCase(Locale.ROOT);
                    if (agent.equals("*") || agent.contains("outreachpilot")) {
                        applies = true;
                        sawGroup = true;
                    }
                }
                case "disallow" -> {
                    if (applies) {
                        robots.rules.add(new Rule(false, value));
                    }
                }
                case "allow" -> {
                    if (applies) {
                        robots.rules.add(new Rule(true, value));
                    }
                }
                default -> {
                    // sitemap, crawl-delay and so on are not needed here
                }
            }
        }
        return robots;
    }

    boolean allowed(String path) {
        if (path == null || path.isEmpty()) {
            path = "/";
        }
        Rule best = null;
        for (Rule rule : rules) {
            if (rule.path().isEmpty()) {
                continue;
            }
            if (path.startsWith(rule.path())) {
                if (best == null || rule.path().length() > best.path().length()) {
                    best = rule;
                }
            }
        }
        return best == null || best.allow();
    }
}
