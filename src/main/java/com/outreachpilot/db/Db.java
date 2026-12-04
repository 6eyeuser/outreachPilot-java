package com.outreachpilot.db;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.postgresql.util.PGobject;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Every query in the app goes through here. Rows come back as JSON-safe maps, so a
 * JSONB column is returned as parsed JSON rather than a driver object.
 */
@Component
public class Db {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public Db(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public List<Map<String, Object>> list(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            out.add(cleanRow(row));
        }
        return out;
    }

    public Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = list(sql, args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int update(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public boolean exists(String sql, Object... args) {
        return !list(sql, args).isEmpty();
    }

    private Map<String, Object> cleanRow(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((key, value) -> out.put(key, clean(value)));
        return out;
    }

    private Object clean(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof PGobject pg) {
            String raw = pg.getValue();
            if (raw != null && (raw.startsWith("{") || raw.startsWith("["))) {
                try {
                    return mapper.readValue(raw, Object.class);
                } catch (Exception e) {
                    return raw;
                }
            }
            return raw;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof java.util.UUID uuid) {
            return uuid.toString();
        }
        if (value instanceof java.math.BigDecimal decimal) {
            return decimal;
        }
        return value;
    }

    public Instant now() {
        return Instant.now();
    }
}
