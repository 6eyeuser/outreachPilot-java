package com.outreachpilot.service;

import com.outreachpilot.ai.ReplyClassifier;
import com.outreachpilot.db.Db;
import com.outreachpilot.leads.DraftService;
import com.outreachpilot.mail.FollowupScheduler;
import com.outreachpilot.mail.GmailClient;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import com.outreachpilot.support.Json;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CronService {

    private final Db db;
    private final DraftService drafts;
    private final FollowupScheduler followups;
    private final GmailClient gmail;
    private final ReplyClassifier classifier;
    private final EventService events;

    public CronService(Db db, DraftService drafts, FollowupScheduler followups,
            GmailClient gmail, ReplyClassifier classifier, EventService events) {
        this.db = db;
        this.drafts = drafts;
        this.followups = followups;
        this.gmail = gmail;
        this.classifier = classifier;
        this.events = events;
    }

    /** Cron endpoints accept either X-Cron-Secret or a Bearer token. */
    public static boolean authorized(String headerSecret, String authorization) {
        String secret = Env.cronSecret();
        if (secret.isEmpty()) {
            return false;
        }
        String presented = headerSecret;
        if (presented == null || presented.isBlank()) {
            presented = authorization == null ? "" : authorization.replaceFirst("(?i)^Bearer\\s+", "");
        }
        return secret.equals(presented);
    }

    public Map<String, Object> followups() {
        // Only leads still in 'contacted' (i.e. no reply) get follow-up drafts.
        List<Map<String, Object>> due = db.list("""
                SELECT f.id, f.lead_id, f.step
                FROM followups f JOIN leads l ON l.id = f.lead_id
                WHERE f.status = 'pending' AND f.due_at <= now() AND l.stage = 'contacted'
                ORDER BY f.due_at ASC""");

        int drafted = 0;
        int alreadyDrafted = 0;
        int skipped = 0;

        for (Map<String, Object> row : due) {
            String leadId = Json.text(row, "lead_id");
            int step = Json.number(row, "step") == null ? 0 : Json.number(row, "step");

            if (hasDraftForStep(leadId, step)) {
                markFollowupDrafted(leadId, step);
                alreadyDrafted++;
                continue;
            }
            try {
                Map<String, Object> result = drafts.create(leadId, step, "A");
                markFollowupDrafted(leadId, step);
                drafted++;
                events.log(leadId, "followup_drafted",
                        Json.map("step", step, "emailId", result.get("emailId")));
            } catch (ApiException e) {
                skipped++;
            }
        }

        // Cadence exhausted with no reply -> lost (reason no_response).
        List<Map<String, Object>> closed = db.list("""
                UPDATE leads SET stage = 'lost'
                WHERE stage = 'contacted' AND id IN (
                  SELECT lead_id FROM emails
                  WHERE step = 2 AND status = 'sent' AND sent_at < now() - interval '5 days'
                )
                RETURNING id""");
        for (Map<String, Object> lead : closed) {
            String leadId = String.valueOf(lead.get("id"));
            cancelPendingFollowups(leadId);
            events.log(leadId, "stage_changed", Json.map(
                    "from", "contacted", "to", "lost", "reason", "no_response"));
        }

        return Json.map(
                "due", due.size(),
                "drafted", drafted,
                "alreadyDrafted", alreadyDrafted,
                "skipped", skipped,
                "closedWithoutResponse", closed.size());
    }

    public Map<String, Object> replies() {
        if (!Env.hasGmail()) {
            throw new ApiException("gmail_not_configured",
                    "Gmail credentials are missing, so sent threads cannot be polled.", 409);
        }

        List<Map<String, Object>> threads = db.list("""
                SELECT DISTINCT ON (e.gmail_thread_id)
                       e.lead_id, e.gmail_thread_id, e.gmail_message_id,
                       c.email AS to_email, l.stage
                FROM emails e
                JOIN leads l ON l.id = e.lead_id
                JOIN contacts c ON c.id = e.contact_id
                WHERE e.status = 'sent' AND l.stage = 'contacted'
                  AND e.gmail_thread_id IS NOT NULL
                ORDER BY e.gmail_thread_id, e.sent_at DESC""");

        int found = 0;
        int errors = 0;

        for (Map<String, Object> thread : threads) {
            String leadId = Json.text(thread, "lead_id");
            String toEmail = Json.text(thread, "to_email");
            String sentMessageId = Json.text(thread, "gmail_message_id");
            try {
                List<GmailClient.ThreadMessage> messages =
                        gmail.thread(Json.text(thread, "gmail_thread_id"));

                GmailClient.ThreadMessage inbound = null;
                for (GmailClient.ThreadMessage message : messages) {
                    if (!message.id().isEmpty()
                            && !message.id().equals(sentMessageId)
                            && message.header("From").toLowerCase(Locale.ROOT)
                                    .contains(toEmail.toLowerCase(Locale.ROOT))) {
                        inbound = message;
                        break;
                    }
                }
                if (inbound == null) {
                    continue;
                }
                if (db.exists("SELECT 1 FROM replies WHERE gmail_message_id = ?", inbound.id())) {
                    continue;
                }

                String snippet = inbound.snippet();
                ReplyClassifier.ReplyClass classified = classifier.classify(snippet);

                db.update("""
                        INSERT INTO replies (lead_id, gmail_message_id, snippet, classification,
                                             suggested_reply)
                        VALUES (?::uuid, ?, ?, ?, ?)
                        ON CONFLICT (gmail_message_id) DO NOTHING""",
                        leadId, inbound.id(), snippet, classified.classification(),
                        classified.suggestedReply());
                followups.cancel(leadId);

                if ("unsubscribe".equals(classified.classification())) {
                    db.update("INSERT INTO suppressions (email, reason) VALUES (?,'unsubscribe') "
                            + "ON CONFLICT DO NOTHING", toEmail.toLowerCase(Locale.ROOT));
                    db.update("UPDATE leads SET stage = 'suppressed' WHERE id = ?::uuid", leadId);
                } else {
                    db.update("UPDATE leads SET stage = 'replied' WHERE id = ?::uuid", leadId);
                }

                events.log(leadId, "replied", Json.map(
                        "classification", classified.classification(),
                        "gmailMessageId", inbound.id()));
                found++;
            } catch (Exception e) {
                errors++;
                org.slf4j.LoggerFactory.getLogger(CronService.class)
                        .error("[cron/replies] lead {}", leadId, e);
            }
        }

        return Json.map("checked", threads.size(), "newReplies", found, "errors", errors);
    }

    private boolean hasDraftForStep(String leadId, int step) {
        return db.exists("SELECT 1 FROM emails WHERE lead_id = ?::uuid AND step = ?", leadId, step);
    }

    private void markFollowupDrafted(String leadId, int step) {
        db.update("UPDATE followups SET status = 'drafted' WHERE lead_id = ?::uuid AND step = ?",
                leadId, step);
    }

    private void cancelPendingFollowups(String leadId) {
        db.update("UPDATE followups SET status = 'cancelled' "
                + "WHERE lead_id = ?::uuid AND status = 'pending'", leadId);
    }
}
