package com.outreachpilot.service;

import com.outreachpilot.ai.DraftWriter;
import com.outreachpilot.db.Db;
import com.outreachpilot.mail.FollowupScheduler;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import com.outreachpilot.support.Json;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class UnsubscribeService {

    private final Db db;
    private final FollowupScheduler followups;
    private final EventService events;

    public UnsubscribeService(Db db, FollowupScheduler followups, EventService events) {
        this.db = db;
        this.followups = followups;
        this.events = events;
    }

    public Map<String, Object> unsubscribe(String rawEmail, String signature) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty() || signature == null || signature.isEmpty()) {
            throw new ApiException("bad_signature", "Missing email or signature", 400);
        }

        String expected = DraftWriter.hmac(email, Env.unsubscribeSecret());
        if (!MessageDigest.isEqual(
                signature.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException("bad_signature", "This opt-out link is not valid", 400);
        }

        db.update("INSERT INTO suppressions (email, reason) VALUES (?,'unsubscribe') "
                + "ON CONFLICT DO NOTHING", email);

        List<Map<String, Object>> leads = db.list("""
                SELECT DISTINCT l.id FROM leads l
                JOIN contacts c ON c.lead_id = l.id WHERE c.email = ?""", email);
        for (Map<String, Object> lead : leads) {
            String leadId = String.valueOf(lead.get("id"));
            db.update("UPDATE leads SET stage = 'suppressed' WHERE id = ?::uuid", leadId);
            followups.cancel(leadId);
            events.log(leadId, "unsubscribed", Json.map("email", email));
        }

        return Json.map("ok", true);
    }
}
