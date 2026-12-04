package com.outreachpilot.leads;

import com.outreachpilot.ai.DraftWriter;
import com.outreachpilot.db.Db;
import com.outreachpilot.service.EventService;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Resolve contact + fact, generate the message, validate it and store a draft.
 * Idempotent: UNIQUE(lead_id, step) plus an explicit existence check.
 */
@Service
public class DraftService {

    private final Db db;
    private final DraftWriter writer;
    private final EventService events;

    public DraftService(Db db, DraftWriter writer, EventService events) {
        this.db = db;
        this.writer = writer;
        this.events = events;
    }

    public Map<String, Object> create(String leadId, int step, String version) {
        if (step < 0 || step > 2) {
            throw ApiException.badRequest("step must be 0, 1 or 2");
        }
        if (!version.equals("A") && !version.equals("B")) {
            throw ApiException.badRequest("version must be A or B");
        }

        Map<String, Object> lead = db.one("""
                SELECT l.*, c.lead_type AS lead_type, c.industry AS campaign_industry
                FROM leads l LEFT JOIN campaigns c ON c.id = l.campaign_id
                WHERE l.id = ?::uuid""", leadId);
        if (lead == null) {
            throw ApiException.notFound("Lead not found");
        }

        String stage = String.valueOf(lead.get("stage"));

        if (step > 0) {
            if (!"contacted".equals(stage)) {
                throw ApiException.conflict("stage_blocks_followup",
                        "Follow-ups need a lead in 'contacted'. This lead is '" + stage + "'.");
            }
            Map<String, Object> prior = db.one(
                    "SELECT id FROM emails WHERE lead_id = ?::uuid AND step = ? AND status = 'sent'",
                    leadId, step - 1);
            if (prior == null) {
                throw ApiException.conflict("previous_step_not_sent",
                        "The previous step has not been sent yet.");
            }
        }

        if (db.one("SELECT id FROM emails WHERE lead_id = ?::uuid AND step = ?", leadId, step) != null) {
            throw ApiException.conflict("exists", "A draft for this step already exists.");
        }

        Map<String, Object> contact = db.one("""
                SELECT * FROM contacts
                WHERE lead_id = ?::uuid AND verify IN ('valid','role_based','risky','unverified')
                ORDER BY (role IS NOT NULL) DESC, (verify = 'valid') DESC, email ASC
                LIMIT 1""", leadId);
        if (contact == null) {
            throw ApiException.conflict("no_contact",
                    "No usable public contact. Enrich the lead or add one manually.");
        }

        Map<String, Object> fact = db.one(
                "SELECT * FROM research_facts WHERE lead_id = ?::uuid ORDER BY fact ASC LIMIT 1",
                leadId);
        if (fact == null) {
            throw ApiException.conflict("no_fact",
                    "No source-backed fact. Enrich the lead first - drafts require a real fact.");
        }

        String email = String.valueOf(contact.get("email"));
        String factText = String.valueOf(fact.get("fact"));

        DraftWriter.Draft draft = writer.draft(new DraftWriter.Args(
                String.valueOf(lead.get("company_name")),
                firstNonBlank(orEmpty(lead.get("industry")), orEmpty(lead.get("campaign_industry"))),
                orEmpty(lead.get("lead_type")).isEmpty() ? "hiring_partner" : orEmpty(lead.get("lead_type")),
                orNull(contact.get("name")),
                orNull(contact.get("role")),
                factText,
                step,
                version));

        String body = draft.body() + "\n\n" + Env.senderName() + writer.footer(email);

        Map<String, Object> inserted = db.one("""
                INSERT INTO emails (lead_id, contact_id, step, version, subject, body, fact_id)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?::uuid)
                ON CONFLICT (lead_id, step) DO NOTHING
                RETURNING id""",
                leadId, String.valueOf(contact.get("id")), step, version,
                draft.subject(), body, String.valueOf(fact.get("id")));
        if (inserted == null) {
            throw ApiException.conflict("exists", "A draft for this step already exists.");
        }

        String emailId = String.valueOf(inserted.get("id"));
        events.log(leadId, "drafted", Map.of(
                "emailId", emailId,
                "step", step,
                "version", version,
                "generatedBy", draft.generatedBy()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("emailId", emailId);
        out.put("subject", draft.subject());
        out.put("body", body);
        out.put("sourceUrl", String.valueOf(fact.get("source_url")));
        out.put("fact", factText);
        out.put("generatedBy", draft.generatedBy());
        return out;
    }

    private static String orEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String firstNonBlank(String first, String second) {
        return first.isEmpty() ? second : first;
    }

    private static String orNull(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
