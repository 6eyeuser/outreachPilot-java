package com.outreachpilot.service;

import com.outreachpilot.db.Db;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Json;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final List<String> EDITABLE = List.of("draft", "approved", "failed");

    private final Db db;
    private final EventService events;

    public EmailService(Db db, EventService events) {
        this.db = db;
        this.events = events;
    }

    public Map<String, Object> queue() {
        List<Map<String, Object>> emails = db.list("""
                SELECT e.id, e.lead_id, e.step, e.version, e.subject, e.body, e.status, e.error,
                       l.company_name, l.domain, c.email AS to_email, c.role AS contact_role,
                       f.fact AS fact, f.source_url AS source_url
                FROM emails e
                JOIN leads l ON l.id = e.lead_id
                JOIN contacts c ON c.id = e.contact_id
                LEFT JOIN research_facts f ON f.id = e.fact_id
                WHERE e.status IN ('draft','approved','failed')
                ORDER BY CASE e.status WHEN 'draft' THEN 0 WHEN 'approved' THEN 1 ELSE 2 END,
                         e.created_at ASC""");
        return Json.map("emails", emails);
    }

    public Map<String, Object> act(String id, String action, String subject, String body) {
        if (action == null || !List.of("edit", "approve", "reject").contains(action)) {
            throw ApiException.badRequest("action must be edit, approve or reject");
        }

        Map<String, Object> email = db.one("SELECT * FROM emails WHERE id = ?::uuid", id);
        if (email == null) {
            throw ApiException.notFound("Email not found");
        }
        String status = Json.text(email, "status");
        if (!EDITABLE.contains(status)) {
            throw ApiException.conflict("locked", "Email is " + status);
        }

        if ("edit".equals(action)) {
            String nextBody = body == null ? Json.text(email, "body") : body;
            if (!nextBody.contains("/unsubscribe")) {
                throw ApiException.badRequest("The opt-out link must stay in the email");
            }
            db.update("UPDATE emails SET subject = ?, body = ?, status = 'draft', error = NULL "
                            + "WHERE id = ?::uuid",
                    subject == null ? Json.text(email, "subject") : subject, nextBody, id);
            events.log(Json.text(email, "lead_id"), "edited", Json.map("emailId", id));
        } else if ("approve".equals(action)) {
            // Re-approving a failed send is the deliberate retry path.
            db.update("UPDATE emails SET status = 'approved', error = NULL WHERE id = ?::uuid", id);
            events.log(Json.text(email, "lead_id"), "approved", Json.map("emailId", id));
        } else {
            db.update("UPDATE emails SET status = 'rejected' WHERE id = ?::uuid", id);
            events.log(Json.text(email, "lead_id"), "rejected", Json.map("emailId", id));
        }

        return Json.map("ok", true);
    }

    public Map<String, Object> rejectedCount() {
        return Json.map("n", db.one("SELECT count(*) AS n FROM emails WHERE status = 'rejected'")
                .get("n"));
    }
}
