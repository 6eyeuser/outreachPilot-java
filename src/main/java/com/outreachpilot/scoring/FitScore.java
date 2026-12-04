package com.outreachpilot.scoring;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Rule-based 0-100 with each contribution explained. No trained model. */
@Component
public class FitScore {

    public record Result(int score, List<Map<String, Object>> reasons) {
    }

    public Result score(
            String summary,
            String industry,
            String targetIndustry,
            String leadType,
            List<String> roles,
            List<String> verifies,
            List<String> facts) {

        List<Map<String, Object>> reasons = new ArrayList<>();
        int[] total = {0};

        String text = ((summary == null ? "" : summary) + " " + (industry == null ? "" : industry))
                .toLowerCase(Locale.ROOT);

        if (targetIndustry != null && !targetIndustry.isBlank()
                && text.contains(targetIndustry.toLowerCase(Locale.ROOT))) {
            add(reasons, total, 25, "Matches the target industry");
        }
        if (facts.stream().anyMatch(f -> f.startsWith("is actively hiring"))) {
            add(reasons, total, 25, "Public signs of active hiring");
        }
        if (facts.stream().anyMatch(f -> f.contains("funding"))) {
            add(reasons, total, 15, "Recent funding announcement (growth signal)");
        }
        if (facts.stream().anyMatch(f -> f.contains("team size"))) {
            add(reasons, total, 10, "Reports team size, so volume is estimable");
        }
        if (roles.stream().anyMatch(r -> r != null && !r.isBlank())) {
            add(reasons, total, 15, "Relevant HR / talent contact found");
        }
        if (verifies.contains("valid")) {
            add(reasons, total, 10, "Has a deliverable named-style email");
        } else if (!verifies.isEmpty()) {
            add(reasons, total, 4, "Only a generic inbox available");
        }
        if ("corporate_training".equals(leadType)
                && text.matches(".*(it services|consulting|bank|fintech|gcc).*")) {
            add(reasons, total, 5, "Large-team profile fits training");
        }

        return new Result(Math.min(100, total[0]), reasons);
    }

    private static void add(List<Map<String, Object>> reasons, int[] total, int points, String reason) {
        total[0] += points;
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("points", points);
        entry.put("reason", reason);
        reasons.add(entry);
    }
}
