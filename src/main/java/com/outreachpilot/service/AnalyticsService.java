package com.outreachpilot.service;

import com.outreachpilot.db.Db;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {

    private final Db db;

    public AnalyticsService(Db db) {
        this.db = db;
    }

    public Map<String, Object> get() {
        List<Map<String, Object>> funnel = db.list(
                "SELECT stage, count(*) AS n FROM leads GROUP BY stage");

        Map<String, Object> totals = db.one("""
                SELECT
                  (SELECT count(*) FROM leads) AS leads,
                  (SELECT count(*) FROM leads WHERE fit_score IS NOT NULL) AS scored,
                  (SELECT count(*) FROM emails WHERE step = 0 AND status = 'sent') AS sent,
                  (SELECT count(*) FROM replies) AS replies,
                  (SELECT count(*) FROM leads WHERE stage IN ('meeting','won')) AS meetings,
                  (SELECT count(*) FROM leads WHERE stage = 'suppressed') AS suppressed""");

        List<Map<String, Object>> byIndustry = db.list("""
                WITH first_sent AS (
                  SELECT DISTINCT lead_id FROM emails WHERE step = 0 AND status = 'sent'
                ), replied AS (
                  SELECT DISTINCT lead_id FROM replies
                ), per_lead AS (
                  SELECT l.id,
                         coalesce(l.industry, 'Unknown') AS industry,
                         (fs.lead_id IS NOT NULL) AS sent,
                         (r.lead_id IS NOT NULL) AS replied,
                         (l.stage IN ('meeting','won')) AS meeting
                  FROM leads l
                  LEFT JOIN first_sent fs ON fs.lead_id = l.id
                  LEFT JOIN replied r ON r.lead_id = l.id
                )
                SELECT industry,
                       count(*) FILTER (WHERE sent) AS sent,
                       count(*) FILTER (WHERE replied) AS replied,
                       count(*) FILTER (WHERE meeting) AS meetings
                FROM per_lead
                GROUP BY industry
                ORDER BY sent DESC, industry ASC""");

        List<Map<String, Object>> byVersion = db.list("""
                SELECT e.version,
                       count(*) AS sent,
                       count(DISTINCT r.lead_id) AS replied
                FROM emails e
                LEFT JOIN replies r ON r.lead_id = e.lead_id
                WHERE e.step = 0 AND e.status = 'sent'
                GROUP BY e.version
                ORDER BY e.version""");

        List<Map<String, Object>> byScore = db.list("""
                SELECT (fit_score / 20) * 20 AS bucket,
                       count(*) AS leads,
                       count(*) FILTER (WHERE stage IN ('replied','meeting','won')) AS engaged
                FROM leads
                WHERE fit_score IS NOT NULL
                GROUP BY bucket
                ORDER BY bucket""");

        if (totals == null) {
            totals = Map.of("leads", 0, "scored", 0, "sent", 0, "replies", 0,
                    "meetings", 0, "suppressed", 0);
        }

        return Map.of(
                "funnel", funnel,
                "totals", totals,
                "byIndustry", byIndustry,
                "byVersion", byVersion,
                "byScore", byScore,
                "note", "Reply and meeting rates are shown. Open rates are not tracked because they are unreliable.");
    }
}
