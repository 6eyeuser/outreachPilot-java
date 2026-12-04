package com.outreachpilot.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.outreachpilot.support.Env;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ReplyClassifier {

    private static final String SYSTEM = """
            Classify a reply to a B2B cold email and suggest a short, honest response (under 60 words).
            Classes: interested, not_now, objection, unsubscribe, other.
            Never make promises about outcomes. If the reply asks to stop, class is unsubscribe and suggested_reply is a one-line apology.
            Output JSON: {"classification": string, "suggested_reply": string}""";

    private static final List<String> ALLOWED =
            List.of("interested", "not_now", "objection", "unsubscribe", "other");

    private final GrokClient grok;

    public ReplyClassifier(GrokClient grok) {
        this.grok = grok;
    }

    public record ReplyClass(String classification, String suggestedReply) {
    }

    public ReplyClass classify(String snippet) {
        if (!Env.hasGrok()) {
            return keyword(snippet);
        }
        try {
            JsonNode out = grok.json(SYSTEM, snippet.substring(0, Math.min(1500, snippet.length())));
            String classification = out.path("classification").asText("");
            if (!ALLOWED.contains(classification)) {
                classification = keyword(snippet).classification();
            }
            String suggestion = out.path("suggested_reply").asText("");
            if (suggestion.length() > 800) {
                suggestion = suggestion.substring(0, 800);
            }
            return new ReplyClass(classification, suggestion);
        } catch (Exception e) {
            return keyword(snippet);
        }
    }

    /** Deterministic fallback so the loop still works without an API key. */
    public ReplyClass keyword(String snippet) {
        String text = (snippet == null ? "" : snippet).toLowerCase(Locale.ROOT);

        if (text.matches("(?s).*(unsubscribe|remove me|stop emailing|don'?t contact|take me off).*")) {
            return new ReplyClass("unsubscribe",
                    "Apologies for the interruption \u2014 you won't hear from me again.");
        }
        if (text.matches("(?s).*(interested|let'?s talk|schedule|set up a call|happy to chat|sounds good|next week).*")) {
            return new ReplyClass("interested",
                    "Thanks for getting back to me. Would Tuesday or Thursday afternoon work for a 15-minute call?");
        }
        if (text.matches("(?s).*(not now|later|next quarter|next year|too busy|revisit|circle back).*")) {
            return new ReplyClass("not_now",
                    "Understood \u2014 I'll check back in a couple of months. Happy to leave it with you until then.");
        }
        if (text.matches("(?s).*(budget|expensive|already have|not a fit|no need|in-house).*")) {
            return new ReplyClass("objection",
                    "That's fair. Would it help if I shared a short outline of how teams in a similar position use this, so you can judge the fit?");
        }
        return new ReplyClass("other", "");
    }

    public Map<String, Object> asMap(ReplyClass reply) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("classification", reply.classification());
        out.put("suggested_reply", reply.suggestedReply());
        return out;
    }
}
