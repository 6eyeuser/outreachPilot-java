package com.outreachpilot.mail;

import com.outreachpilot.db.Db;
import org.springframework.stereotype.Component;

@Component
public class FollowupScheduler {

    public static final int[] FOLLOWUP_DAYS = {3, 10}; // step 1 at +3d, step 2 at +10d

    private final Db db;

    public FollowupScheduler(Db db) {
        this.db = db;
    }

    public void schedule(String leadId) {
        db.update("""
                INSERT INTO followups (lead_id, step, due_at) VALUES
                  (?::uuid, 1, now() + interval '3 days'),
                  (?::uuid, 2, now() + interval '10 days')
                ON CONFLICT (lead_id, step) DO NOTHING""", leadId, leadId);
    }

    public void cancel(String leadId) {
        db.update("UPDATE followups SET status = 'cancelled' "
                + "WHERE lead_id = ?::uuid AND status = 'pending'", leadId);
    }
}
