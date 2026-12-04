package com.outreachpilot.service;

import com.outreachpilot.db.Db;
import com.outreachpilot.discovery.DiscoveryService;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Json;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CampaignService {

    private static final List<String> LEAD_TYPES =
            List.of("hiring_partner", "corporate_training", "college");

    private final Db db;
    private final DiscoveryService discovery;
    private final EventService events;

    public CampaignService(Db db, DiscoveryService discovery, EventService events) {
        this.db = db;
        this.discovery = discovery;
        this.events = events;
    }

    public Map<String, Object> create(String industry, String location, String leadType) {
        if (industry == null || industry.trim().length() < 2 || industry.trim().length() > 80) {
            throw ApiException.badRequest("industry must be between 2 and 80 characters");
        }
        if (location != null && location.length() > 60) {
            throw ApiException.badRequest("location must be 60 characters or fewer");
        }
        String type = leadType == null || leadType.isBlank() ? "hiring_partner" : leadType;
        if (!LEAD_TYPES.contains(type)) {
            throw ApiException.badRequest("leadType must be one of " + LEAD_TYPES);
        }

        Map<String, Object> campaign = db.one(
                "INSERT INTO campaigns (industry, lead_type) VALUES (?, ?) RETURNING id",
                industry.trim(), type);
        if (campaign == null) {
            throw new ApiException("internal_error", "Could not create campaign", 500);
        }
        String campaignId = String.valueOf(campaign.get("id"));

        DiscoveryService.DiscoveryResult result = discovery.searchCompanies(industry.trim(), location, 20);
        int added = 0;

        for (DiscoveryService.Candidate candidate : result.candidates()) {
            Map<String, Object> row = db.one("""
                    INSERT INTO leads (campaign_id, company_name, domain, website, industry,
                                        location, summary, source_url)
                    VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (domain) DO NOTHING
                    RETURNING id""",
                    campaignId,
                    candidate.name(),
                    candidate.domain(),
                    candidate.website(),
                    industry.trim(),
                    location == null || location.isBlank() ? null : location.trim(),
                    candidate.summary(),
                    candidate.source());
            if (row != null) {
                added++;
                events.log(String.valueOf(row.get("id")), "lead_found",
                        Map.of("source", candidate.source(), "campaignId", campaignId));
            }
        }

        events.log(null, "campaign_created", Json.map(
                "campaignId", campaignId,
                "industry", industry.trim(),
                "location", location == null || location.isBlank() ? null : location.trim(),
                "leadType", type,
                "found", result.candidates().size(),
                "added", added));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("campaignId", campaignId);
        out.put("found", result.candidates().size());
        out.put("added", added);
        out.put("duplicates", result.candidates().size() - added);
        out.put("mode", result.mode());
        out.put("queries", result.queries());
        return out;
    }

    public List<Map<String, Object>> recent() {
        return db.list("""
                SELECT c.*, count(l.id) AS lead_count
                FROM campaigns c LEFT JOIN leads l ON l.campaign_id = c.id
                GROUP BY c.id ORDER BY c.created_at DESC LIMIT 20""");
    }
}
