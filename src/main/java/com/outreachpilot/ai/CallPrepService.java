package com.outreachpilot.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CallPrepService {

    private static final String SYSTEM = """
            You prepare a business development trainee for a discovery call. Use only the provided data.
            Do not invent facts about the company. Responses to objections must be honest and avoid unverifiable promises.
            Output JSON: {"summary": string, "likely_needs": string[], "likely_objections": [{"objection": string, "honest_response": string}], "questions_to_ask": string[]}""";

    private final GrokClient grok;
    private final ObjectMapper mapper;

    public CallPrepService(GrokClient grok, ObjectMapper mapper) {
        this.grok = grok;
        this.mapper = mapper;
    }

    public JsonNode prepare(Map<String, Object> lead, List<String> facts) {
        String user;
        try {
            user = mapper.writeValueAsString(Map.of("lead", lead, "facts", facts));
        } catch (Exception e) {
            user = "{}";
        }
        if (user.length() > 6000) {
            user = user.substring(0, 6000);
        }
        return grok.json(SYSTEM, user);
    }
}
