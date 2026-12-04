package com.outreachpilot.web;

import com.outreachpilot.service.AnalyticsService;
import com.outreachpilot.service.CronService;
import com.outreachpilot.service.UnsubscribeService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MiscController {

    private final AnalyticsService analytics;
    private final UnsubscribeService unsubscribes;
    private final CronService cron;

    public MiscController(AnalyticsService analytics, UnsubscribeService unsubscribes,
            CronService cron) {
        this.analytics = analytics;
        this.unsubscribes = unsubscribes;
        this.cron = cron;
    }

    @GetMapping("/api/analytics")
    public Map<String, Object> analytics() {
        return analytics.get();
    }

    @PostMapping("/api/unsubscribe")
    public Map<String, Object> unsubscribe(@RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> in = body == null ? Map.of() : body;
        return unsubscribes.unsubscribe(text(in, "e"), text(in, "s"));
    }

    @PostMapping("/api/cron/followups")
    public Map<String, Object> cronFollowups(
            @RequestHeader(value = "X-Cron-Secret", required = false) String secret,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        requireCron(secret, authorization);
        return cron.followups();
    }

    @PostMapping("/api/cron/replies")
    public Map<String, Object> cronReplies(
            @RequestHeader(value = "X-Cron-Secret", required = false) String secret,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        requireCron(secret, authorization);
        return cron.replies();
    }

    private static void requireCron(String secret, String authorization) {
        if (!CronService.authorized(secret, authorization)) {
            throw new com.outreachpilot.support.ApiException(
                    "unauthorized", "Send the cron secret in X-Cron-Secret", 401);
        }
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
