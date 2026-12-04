package com.outreachpilot.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class DraftWriter {

    private static final String SYSTEM = """
            You write short, honest B2B cold emails for a business development trainee.
            Rules:
            - 90 words or fewer in the body. Plain text. No emojis, no hype words.
            - Mention exactly ONE fact from the provided facts, naturally. Do not invent any other facts, numbers or claims.
            - State one clear, modest ask (a 15-minute call).
            - Do not promise outcomes, placements or salaries.
            - Do not include a signature or unsubscribe line (added by the system).
            Output JSON: {"subject": string, "body": string}""";

    private static final List<String> STEP_GUIDE = List.of(
            "First outreach.",
            "Short follow-up, add a new angle, one sentence of context.",
            "Final polite note, no pressure.");

    private final GrokClient grok;
    private final ObjectMapper mapper;

    public DraftWriter(GrokClient grok, ObjectMapper mapper) {
        this.grok = grok;
        this.mapper = mapper;
    }

    public record Draft(String subject, String body, String generatedBy) {
    }

    public record Args(
            String company,
            String industry,
            String leadType,
            String contactName,
            String contactRole,
            String fact,
            int step,
            String version) {
    }

    public String unsubscribeLink(String email) {
        String secret = Env.unsubscribeSecret();
        String signature = hmac(email.toLowerCase(java.util.Locale.ROOT), secret);
        return Env.appBaseUrl() + "/unsubscribe.html?e="
                + URLEncoder.encode(email, StandardCharsets.UTF_8)
                + "&s=" + signature;
    }

    public static String hmac(String value, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String hex = HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
            return hex.substring(0, 24);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not sign the opt-out link", e);
        }
    }

    public String footer(String email) {
        return "\n\n\u2014\nIf this isn't relevant, you can opt out here and I won't contact you again: "
                + unsubscribeLink(email);
    }

    public Draft draft(Args args) {
        if (!Env.hasGrok()) {
            Draft out = template(args);
            validate(out, args.fact());
            return new Draft(out.subject(), out.body(), "local-template");
        }

        ObjectNode user = mapper.createObjectNode();
        user.put("company", args.company());
        user.put("industry", args.industry());
        user.put("partnership_type", args.leadType());
        user.put("recipient_name", blankToUnknown(args.contactName()));
        user.put("recipient_role", blankToUnknown(args.contactRole()));
        user.put("fact", args.fact());
        user.put("step_guide", args.step() >= 0 && args.step() < STEP_GUIDE.size()
                ? STEP_GUIDE.get(args.step())
                : "Follow-up.");
        user.put("sender_name", Env.senderName());
        user.put("variant", "A".equals(args.version()) ? "direct, ask first" : "question-led opening");

        JsonNode out = grok.json(SYSTEM, user.toString());
        Draft draft = new Draft(
                out.path("subject").asText("").trim(),
                out.path("body").asText("").trim(),
                "grok");
        validate(draft, args.fact());
        return draft;
    }

    private static String blankToUnknown(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private static String firstName(String name, String company) {
        String cleaned = name == null ? "" : name.trim();
        if (!cleaned.isEmpty()) {
            return cleaned.split("\\s+")[0];
        }
        String first = company == null ? "" : company.trim().split("\\s+")[0];
        return first.isEmpty() ? "there" : first + " team";
    }

    /** The quoted part of a stored fact, for a human-sounding sentence. */
    private static String factQuote(String fact) {
        int index = fact.indexOf(':');
        String tail = (index >= 0 ? fact.substring(index + 1) : fact).trim();
        return tail.replaceAll("^[\"\u201c]|[\"\u201d]$", "").trim();
    }

    private Draft template(Args args) {
        String hi = "Hi " + firstName(args.contactName(), args.company()) + ",";
        String quote = factQuote(args.fact());
        if (quote.length() > 240) {
            quote = quote.substring(0, 240);
        }
        String industry = args.industry() == null || args.industry().isBlank() ? "engineering" : args.industry();

        if (args.step() == 0) {
            return new Draft(
                    "Quick question about " + args.company(),
                    hi + "\n\nI came across " + args.company() + " while researching " + industry
                            + " teams, and one thing stood out:\n\n\"" + quote
                            + "\"\n\nI run structured engineering upskilling programmes and wanted to ask"
                            + " whether a 15-minute call would be useful to see if there is a fit."
                            + " Happy to keep it short.\n\nWould next week work?",
                    "local-template");
        }

        if (args.step() == 1) {
            return new Draft(
                    "Following up: " + args.company(),
                    hi + "\n\nA short follow-up on my note about " + args.company()
                            + ". For context: \"" + quote + "\"\n\nIf engineering upskilling is on your"
                            + " radar, a 15-minute call is all I'd ask for. If it isn't, no problem at all."
                            + "\n\nWould next week work?",
                    "local-template");
        }

        return new Draft(
                "Closing the loop, " + args.company(),
                hi + "\n\nI'll leave it here after this note. One thing I had noticed: \"" + quote
                        + "\"\n\nIf engineering upskilling becomes a priority later, I'd be glad to talk"
                        + " for 15 minutes. No pressure either way.\n\nThanks for your time.",
                "local-template");
    }

    /** Reject outputs that invent claims, add links or read like spam. */
    public static void validate(Draft out, String fact) {
        String body = out.body() == null ? "" : out.body().trim();
        String subject = out.subject() == null ? "" : out.subject().trim();
        int words = body.isEmpty() ? 0 : body.split("\\s+").length;

        if (subject.isEmpty() || subject.length() > 90) {
            throw new ApiException("bad_subject", "Subject is empty or too long", 422);
        }
        if (body.isEmpty() || words > 120) {
            throw new ApiException("draft_too_long", "Draft is longer than 120 words", 422);
        }
        if (body.matches("(?is).*(guarantee|100%|best in class|act now|limited time).*")) {
            throw new ApiException("hype_language", "Draft contains hype language", 422);
        }
        if (body.matches("(?is).*(https?://|www\\.).*")) {
            throw new ApiException("unexpected_link", "Links may only come from the system footer", 422);
        }

        // The only number the writer is allowed to introduce is the ask itself.
        String withoutAsk = body.replaceAll("(?i)15[-\\s]minute", "");
        if (withoutAsk.matches("(?s).*\\d{2,}.*") && (fact == null || !fact.matches("(?s).*\\d{2,}.*"))) {
            throw new ApiException("invented_number",
                    "Draft contains a number that is not in the source fact", 422);
        }
    }
}
