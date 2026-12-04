package com.outreachpilot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.outreachpilot.db.Db;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Everything that changes state leaves an event behind. */
@Service
public class EventService {

    private final Db db;
    private final ObjectMapper mapper;

    public EventService(Db db, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public void log(String leadId, String type, Map<String, Object> payload) {
        db.update(
                "insert into events (lead_id, type, payload) values (?::uuid, ?, ?::jsonb)",
                leadId,
                type,
                write(payload));
    }

    public void log(String leadId, String type) {
        log(leadId, type, Map.of());
    }

    public String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
