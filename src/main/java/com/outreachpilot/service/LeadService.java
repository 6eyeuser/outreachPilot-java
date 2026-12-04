package com.outreachpilot.service;

import com.outreachpilot.ai.CallPrepService;
import com.outreachpilot.db.Db;
import com.outreachpilot.enrichment.EmailVerifier;
import com.outreachpilot.enrichment.Extractor;
import com.outreachpilot.enrichment.PageFetcher;
import com.outreachpilot.mail.FollowupScheduler;
import com.outreachpilot.model.Stage;
import com.outreachpilot.scoring.FitScore;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Json;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class LeadService {

    private static final List<String> PATHS = List.of("", "/about", "/careers", "/contact", "/team");

    private final Db db;
    private final PageFetcher fetcher;
    private final Extractor extractor;
    private final EmailVerifier verifier;
    private final FitScore fitScore;
    private final CallPrepService callPrep;
    private final FollowupScheduler followups;
    private final EventService events;

    public LeadService(Db db, PageFetcher fetcher, Extractor extractor, EmailVerifier verifier,
            FitScore fitScore, CallPrepService callPrep, FollowupScheduler followups,
            EventService events) {
        this.db = db;
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.verifier = verifier;
        this.fitScore = fitScore;
        this.callPrep = callPrep;
        this.followups = followups;
        this.events = events;
    }

    private static final String LEAD_SELECT = """
            SELECT l.*,
                   (SELECT count(*) FROM contacts c WHERE c.lead_id = l.id) AS contact_count,
                   (SELECT c.verify FROM contacts c WHERE c.lead_id = l.id
                     ORDER BY (verify='valid') DESC LIMIT 1) AS contact_verify,
                   (SELECT count(*) FROM research_facts f WHERE f.lead_id = l.id) AS fact_count,
                   (SELECT count(*) FROM emails e WHERE e.lead_id = l.id
                     AND e.status IN ('draft','approved','failed')) AS pending_drafts
            FROM leads l""";

    public Map<String, Object> list(String stage, int minScore, String industry) {
        List<String> where = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (stage != null && Stage.isStage(stage)) {
            params.add(stage);
            where.add("l.stage = ?::lead_stage");
        }
        if (minScore > 0) {
            params.add(minScore);
            where.add("l.fit_score >= ?");
        }
        if (industry != null && !industry.isBlank()) {
            params.add(industry);
            where.add("l.industry = ?");
        }

        String sql = LEAD_SELECT
                + (where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where))
                + " ORDER BY l.fit_score DESC NULLS LAST, l.created_at DESC";
        List<Map<String, Object>> leads = db.list(sql, params.toArray());
        return Json.map("leads", leads, "count", leads.size());
    }

    public Map<String, Object> detail(String id) {
        Map<String, Object> lead = db.one("""
                SELECT l.*, c.industry AS campaign_industry, c.lead_type
                FROM leads l LEFT JOIN campaigns c ON c.id = l.campaign_id
                WHERE l.id = ?::uuid""", id);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }

        List<Map<String, Object>> contacts = db.list(
                "SELECT * FROM contacts WHERE lead_id = ?::uuid "
                        + "ORDER BY (role IS NOT NULL) DESC, email", id);
        List<Map<String, Object>> facts = db.list(
                "SELECT * FROM research_facts WHERE lead_id = ?::uuid ORDER BY fact", id);
        List<Map<String, Object>> emails = db.list("""
                SELECT e.*, c.email AS to_email, f.fact AS fact, f.source_url AS fact_source
                FROM emails e
                JOIN contacts c ON c.id = e.contact_id
                LEFT JOIN research_facts f ON f.id = e.fact_id
                WHERE e.lead_id = ?::uuid
                ORDER BY e.step ASC""", id);
        List<Map<String, Object>> replies = db.list(
                "SELECT * FROM replies WHERE lead_id = ?::uuid ORDER BY received_at DESC", id);
        List<Map<String, Object>> timeline = db.list(
                "SELECT * FROM events WHERE lead_id = ?::uuid ORDER BY created_at DESC LIMIT 40", id);
        List<Map<String, Object>> followupRows = db.list(
                "SELECT * FROM followups WHERE lead_id = ?::uuid ORDER BY step", id);

        Object reasons = lead.get("fit_reasons");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("lead", lead);
        out.put("contacts", contacts);
        out.put("facts", facts);
        out.put("emails", emails);
        out.put("replies", replies);
        out.put("events", timeline);
        out.put("followups", followupRows);
        out.put("reasons", reasons instanceof List<?> ? reasons : List.of());
        return out;
    }

    public Map<String, Object> enrich(String id) {
        Map<String, Object> lead = db.one("SELECT * FROM leads WHERE id = ?::uuid", id);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }

        int emailsAdded = 0;
        int factsAdded = 0;
        int pagesFetched = 0;
        String website = String.valueOf(lead.get("website"));
        String domain = String.valueOf(lead.get("domain"));

        for (String path : PATHS) {
            String url = website + path;
            String html = fetcher.fetch(url);
            if (html == null) {
                continue;
            }
            pagesFetched++;
            Extractor.Extracted extracted = extractor.extract(html, domain);

            for (Extractor.ContactDraft contact : extracted.emails()) {
                String status = verifier.verify(contact.email());
                if ("invalid".equals(status)) {
                    continue;
                }
                Map<String, Object> row = db.one("""
                        INSERT INTO contacts (lead_id, role, email, email_source_url, verify)
                        VALUES (?::uuid, ?, ?, ?, ?::verify_status)
                        ON CONFLICT (lead_id, email) DO NOTHING
                        RETURNING id""",
                        id, contact.role(), contact.email().toLowerCase(java.util.Locale.ROOT),
                        url, status);
                if (row != null) {
                    emailsAdded++;
                }
            }

            for (String fact : extracted.facts()) {
                Map<String, Object> row = db.one("""
                        INSERT INTO research_facts (lead_id, fact, source_url)
                        VALUES (?::uuid, ?, ?)
                        ON CONFLICT DO NOTHING
                        RETURNING id""", id, fact, url);
                if (row != null) {
                    factsAdded++;
                }
            }
        }

        db.update("UPDATE leads SET enriched_at = now() WHERE id = ?::uuid", id);
        events.log(id, "enriched", Json.map(
                "emailsAdded", emailsAdded,
                "factsAdded", factsAdded,
                "pagesFetched", pagesFetched));

        return Json.map("emailsAdded", emailsAdded, "factsAdded", factsAdded,
                "pagesFetched", pagesFetched);
    }

    public Map<String, Object> score(String id) {
        Map<String, Object> lead = db.one("""
                SELECT l.*, c.industry AS target, c.lead_type AS lead_type
                FROM leads l LEFT JOIN campaigns c ON c.id = l.campaign_id
                WHERE l.id = ?::uuid""", id);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }

        List<Map<String, Object>> contacts = db.list(
                "SELECT role, verify FROM contacts WHERE lead_id = ?::uuid", id);
        List<Map<String, Object>> facts = db.list(
                "SELECT fact FROM research_facts WHERE lead_id = ?::uuid", id);

        String target = Json.text(lead, "target");
        if (target.isEmpty()) {
            target = Json.text(lead, "industry");
        }
        String leadType = Json.text(lead, "lead_type");
        if (leadType.isEmpty()) {
            leadType = "hiring_partner";
        }

        FitScore.Result result = fitScore.score(
                Json.text(lead, "summary"),
                Json.text(lead, "industry"),
                target,
                leadType,
                contacts.stream().map(c -> (String) c.get("role")).filter(java.util.Objects::nonNull).toList(),
                contacts.stream().map(c -> Json.text(c, "verify")).toList(),
                facts.stream().map(f -> Json.text(f, "fact")).toList());

        db.update("UPDATE leads SET fit_score = ?, fit_reasons = ?::jsonb WHERE id = ?::uuid",
                result.score(), events.write(result.reasons()), id);
        events.log(id, "scored", Json.map("score", result.score()));

        return Json.map("score", result.score(), "reasons", result.reasons());
    }

    public Map<String, Object> addContact(String id, String email, String name, String role,
            String sourceUrl) {
        if (email == null || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw ApiException.badRequest("A valid email is required");
        }
        if (sourceUrl == null || !sourceUrl.matches("^https?://.+")) {
            throw ApiException.badRequest("sourceUrl must be a public http(s) URL");
        }
        if (db.one("SELECT id FROM leads WHERE id = ?::uuid", id) == null) {
            throw ApiException.notFound("Lead not found");
        }

        String lower = email.toLowerCase(java.util.Locale.ROOT);
        String status = verifier.verify(lower);

        Map<String, Object> row = db.one("""
                INSERT INTO contacts (lead_id, name, role, email, email_source_url, verify)
                VALUES (?::uuid, ?, ?, ?, ?, ?::verify_status)
                ON CONFLICT (lead_id, email) DO NOTHING
                RETURNING id""", id, name, role, lower, sourceUrl, status);
        if (row == null) {
            throw ApiException.conflict("exists", "That contact already exists for this lead");
        }

        events.log(id, "contact_added", Json.map("email", lower, "verify", status,
                "source", sourceUrl));
        return Json.map("contactId", String.valueOf(row.get("id")), "verify", status);
    }

    public Map<String, Object> moveStage(String id, String to, String note) {
        if (to == null || !Stage.isStage(to)) {
            throw ApiException.badRequest("to is not a valid stage");
        }
        Map<String, Object> lead = db.one("SELECT id, stage FROM leads WHERE id = ?::uuid", id);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }
        String from = String.valueOf(lead.get("stage"));
        if (!Stage.canMove(from, to)) {
            throw ApiException.conflict("illegal_transition", from + " \u2192 " + to + " is not allowed");
        }

        db.update("UPDATE leads SET stage = ?::lead_stage WHERE id = ?::uuid", to, id);
        if (List.of("replied", "meeting", "won", "lost", "suppressed").contains(to)) {
            followups.cancel(id);
        }
        events.log(id, "stage_changed", Json.map("from", from, "to", to, "note", note));

        return Json.map("ok", true, "stage", to);
    }

    public com.fasterxml.jackson.databind.JsonNode callPrepFor(String id) {
        Map<String, Object> lead = db.one("SELECT * FROM leads WHERE id = ?::uuid", id);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }
        List<Map<String, Object>> facts = db.list(
                "SELECT fact FROM research_facts WHERE lead_id = ?::uuid", id);
        if (facts.isEmpty()) {
            throw ApiException.conflict("no_fact",
                    "Enrich the lead first so call prep has real data to work from.");
        }

        Map<String, Object> brief = new LinkedHashMap<>();
        brief.put("company_name", lead.get("company_name"));
        brief.put("industry", lead.get("industry"));
        brief.put("location", lead.get("location"));
        brief.put("summary", lead.get("summary"));
        brief.put("stage", lead.get("stage"));
        brief.put("fit_score", lead.get("fit_score"));

        return callPrep.prepare(brief, facts.stream().map(f -> Json.text(f, "fact")).toList());
    }
}
