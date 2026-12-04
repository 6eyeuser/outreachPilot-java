package com.outreachpilot.mail;

import com.outreachpilot.db.Db;
import com.outreachpilot.support.Env;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The only path to Gmail. Every rule from the design doc is enforced here, and
 * send refuses to proceed unless this returns ok.
 */
@Component
public class SendGate {

    public static final Map<String, String> REASONS = Map.ofEntries(
            Map.entry("not_found", "Email not found"),
            Map.entry("not_approved", "Email has not been approved"),
            Map.entry("suppressed", "Recipient is on the suppression list"),
            Map.entry("invalid_email", "Recipient address failed verification"),
            Map.entry("stage_blocks_followup",
                    "Lead has already replied or the stage no longer allows a follow-up"),
            Map.entry("missing_optout", "Email is missing the unsubscribe link"),
            Map.entry("daily_cap", "Daily send cap reached"),
            Map.entry("domain_cooldown",
                    "Another contact at this domain was emailed in the last 30 days"),
            Map.entry("demo_mode_block",
                    "Demo mode is on and this recipient is not in TEST_ALLOWLIST"));

    private static final List<String> BLOCKED_STAGES =
            List.of("replied", "meeting", "won", "lost", "suppressed");

    private final Db db;

    public SendGate(Db db) {
        this.db = db;
    }

    public record SendableEmail(
            String id, String leadId, String contactId, int step, String subject, String body,
            String status, String toEmail, String verify, String stage, String domain) {
    }

    public record GateResult(boolean ok, String reason, SendableEmail row) {
        public static GateResult blocked(String reason) {
            return new GateResult(false, reason, null);
        }
    }

    public GateResult check(String emailId) {
        Map<String, Object> row = db.one("""
                SELECT e.id, e.lead_id, e.contact_id, e.step, e.subject, e.body, e.status,
                       c.email AS to_email, c.verify, l.stage, l.domain
                FROM emails e
                JOIN contacts c ON c.id = e.contact_id
                JOIN leads l ON l.id = e.lead_id
                WHERE e.id = ?::uuid""", emailId);

        if (row == null) {
            return GateResult.blocked("not_found");
        }

        SendableEmail mail = new SendableEmail(
                text(row, "id"),
                text(row, "lead_id"),
                text(row, "contact_id"),
                number(row, "step"),
                text(row, "subject"),
                text(row, "body"),
                text(row, "status"),
                text(row, "to_email"),
                text(row, "verify"),
                text(row, "stage"),
                text(row, "domain"));

        if (!"approved".equals(mail.status())) {
            return GateResult.blocked("not_approved");
        }
        if (db.exists("SELECT 1 FROM suppressions WHERE email = ?",
                mail.toEmail().toLowerCase(Locale.ROOT))) {
            return GateResult.blocked("suppressed");
        }
        if ("invalid".equals(mail.verify())) {
            return GateResult.blocked("invalid_email");
        }
        if (mail.step() > 0 && BLOCKED_STAGES.contains(mail.stage())) {
            return GateResult.blocked("stage_blocks_followup");
        }
        if (!mail.body().contains("/unsubscribe")) {
            return GateResult.blocked("missing_optout");
        }

        Integer today = db.one("""
                SELECT count(*) AS n FROM emails
                WHERE status = 'sent' AND sent_at::date = now()::date""") == null
                        ? 0
                        : number(db.one("""
                                SELECT count(*) AS n FROM emails
                                WHERE status = 'sent' AND sent_at::date = now()::date"""), "n");
        if (today >= Env.dailySendCap()) {
            return GateResult.blocked("daily_cap");
        }

        boolean recent = db.exists("""
                SELECT 1 FROM emails e
                JOIN leads l ON l.id = e.lead_id
                WHERE l.domain = ? AND e.status = 'sent' AND e.lead_id <> ?::uuid
                  AND e.sent_at > now() - interval '30 days'""",
                mail.domain(), mail.leadId());
        if (recent) {
            return GateResult.blocked("domain_cooldown");
        }

        if (Env.isDemoMode() && !Env.testAllowlist().contains(
                mail.toEmail().toLowerCase(Locale.ROOT))) {
            return GateResult.blocked("demo_mode_block");
        }

        return new GateResult(true, null, mail);
    }

    static String text(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    static int number(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Number n ? n.intValue() : 0;
    }
}
