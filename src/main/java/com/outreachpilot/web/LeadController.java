package com.outreachpilot.web;

import com.outreachpilot.leads.DraftService;
import com.outreachpilot.service.LeadService;
import com.outreachpilot.support.ApiException;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leads")
public class LeadController {

    private final LeadService leads;
    private final DraftService drafts;

    public LeadController(LeadService leads, DraftService drafts) {
        this.leads = leads;
        this.drafts = drafts;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestParam(required = false) String stage,
            @RequestParam(required = false, defaultValue = "0") String minScore,
            @RequestParam(required = false) String industry) {
        int score;
        try {
            score = Integer.parseInt(minScore);
        } catch (NumberFormatException e) {
            score = 0;
        }
        return leads.list(stage, score, industry);
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable String id) {
        return leads.detail(id);
    }

    @PostMapping("/{id}/enrich")
    public Map<String, Object> enrich(@PathVariable String id) {
        return leads.enrich(id);
    }

    @PostMapping("/{id}/score")
    public Map<String, Object> score(@PathVariable String id) {
        return leads.score(id);
    }

    @PostMapping("/{id}/draft")
    public Map<String, Object> draft(@PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> in = body == null ? Map.of() : body;
        int step = 0;
        Object rawStep = in.get("step");
        if (rawStep instanceof Number n) {
            step = n.intValue();
        } else if (rawStep != null && !String.valueOf(rawStep).isBlank()) {
            try {
                step = Integer.parseInt(String.valueOf(rawStep));
            } catch (NumberFormatException e) {
                throw ApiException.badRequest("step must be a whole number");
            }
        }
        String version = in.get("version") == null ? "A" : String.valueOf(in.get("version"));
        return drafts.create(id, step, version);
    }

    @PatchMapping("/{id}/stage")
    public Map<String, Object> stage(@PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> in = body == null ? Map.of() : body;
        return leads.moveStage(id, text(in, "to"), text(in, "note"));
    }

    @PostMapping("/{id}/contacts")
    public Map<String, Object> addContact(@PathVariable String id,
            @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> in = body == null ? Map.of() : body;
        return leads.addContact(id, text(in, "email"), text(in, "name"), text(in, "role"),
                text(in, "sourceUrl"));
    }

    @PostMapping("/{id}/callprep")
    public com.fasterxml.jackson.databind.JsonNode callPrep(@PathVariable String id) {
        return leads.callPrepFor(id);
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
