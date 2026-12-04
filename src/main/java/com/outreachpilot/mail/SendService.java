package com.outreachpilot.mail;

import com.outreachpilot.ai.DraftWriter;
import com.outreachpilot.db.Db;
import com.outreachpilot.model.Stage;
import com.outreachpilot.service.EventService;
import com.outreachpilot.support.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class SendService {

    private final SendGate gate;
    private final GmailClient gmail;
    private final DraftWriter drafts;
    private final FollowupScheduler followups;
    private final EventService events;
    private final Db db;

    public SendService(SendGate gate, GmailClient gmail, DraftWriter drafts,
            FollowupScheduler followups, EventService events, Db db) {
        this.gate = gate;
        this.gmail = gmail;
        this.drafts = drafts;
        this.followups = followups;
        this.events = events;
        this.db = db;
    }

    public Map<String, Object> send(String emailId) {
        SendGate.GateResult gateResult = gate.check(emailId);
        if (!gateResult.ok()) {
            String reason = gateResult.reason();
            int status = switch (reason) {
                case "daily_cap" -> 429;
                case "not_found" -> 404;
                default -> 409;
            };
            throw new ApiException(reason,
                    "Blocked: " + SendGate.REASONS.getOrDefault(reason, reason), status);
        }
        SendGate.SendableEmail row = gateResult.row();

        // Claim the row before touching Gmail so a double-click cannot send twice.
        int claimed = db.update("UPDATE emails SET status = 'failed', error = 'sending' "
                + "WHERE id = ?::uuid AND status = 'approved'", row.id());
        if (claimed == 0) {
            throw ApiException.conflict("already_processing", "This email is already being sent");
        }

        try {
            Map<String, Object> previous = db.one("""
                    SELECT gmail_thread_id FROM emails
                    WHERE lead_id = ?::uuid AND step = 0 AND gmail_thread_id IS NOT NULL""",
                    row.leadId());

            GmailClient.Sent sent = gmail.send(
                    row.toEmail(),
                    row.subject(),
                    row.body(),
                    row.step() > 0 ? SendGate.text(previous, "gmail_thread_id") : null,
                    drafts.unsubscribeLink(row.toEmail()));

            db.update("""
                    UPDATE emails
                    SET status = 'sent', error = NULL, sent_at = now(),
                        gmail_message_id = ?, gmail_thread_id = ?
                    WHERE id = ?::uuid""",
                    sent.messageId(), sent.threadId(), row.id());

            if (row.step() == 0 && Stage.isStage(row.stage())
                    && Stage.canMove(row.stage(), "contacted")) {
                db.update("UPDATE leads SET stage = 'contacted' WHERE id = ?::uuid", row.leadId());
                followups.schedule(row.leadId());
                events.log(row.leadId(), "stage_changed",
                        Map.of("from", row.stage(), "to", "contacted"));
            }

            events.log(row.leadId(), "sent", Map.of("emailId", row.id(), "step", row.step()));

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", true);
            out.put("threadId", sent.threadId());
            return out;
        } catch (Exception e) {
            String message = e.getMessage() == null ? "Gmail send failed" : e.getMessage();
            db.update("UPDATE emails SET status = 'failed', error = ? WHERE id = ?::uuid",
                    message.length() > 300 ? message.substring(0, 300) : message, row.id());
            events.log(row.leadId(), "send_failed", Map.of("error", message));
            throw new ApiException("send_failed",
                    message + ". Re-approve to retry deliberately.", 502);
        }
    }
}
