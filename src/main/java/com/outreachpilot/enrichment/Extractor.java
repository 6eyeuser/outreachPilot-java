package com.outreachpilot.enrichment;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

/** Only what the page itself publishes: addresses it links, and sentences it writes. */
@Component
public class Extractor {

    private static final Pattern EMAIL = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern ROLE = Pattern.compile(
            "(head of (hr|people|talent|l&d|learning)|hr (head|manager|director)|talent acquisition|l&d"
                    + "|learning (and|&) development|chief (people|human)|recruit|campus|placement|training)",
            Pattern.CASE_INSENSITIVE);

    private record FactPattern(Pattern pattern, String label) {
    }

    private static final List<FactPattern> FACT_PATTERNS = List.of(
            new FactPattern(Pattern.compile("(we('| a)re hiring|open positions|join our team|careers)",
                    Pattern.CASE_INSENSITIVE), "is actively hiring"),
            new FactPattern(Pattern.compile("(raised|funding|series [a-d]|seed round)",
                    Pattern.CASE_INSENSITIVE), "recently announced funding"),
            new FactPattern(Pattern.compile("(launched|introducing|new product|now available)",
                    Pattern.CASE_INSENSITIVE), "recently launched a product or feature"),
            new FactPattern(Pattern.compile("(\\d{2,5}\\+?\\s*(employees|engineers|team members))",
                    Pattern.CASE_INSENSITIVE), "reports team size on its site"));

    public record ContactDraft(String email, String role) {
    }

    public record Extracted(List<ContactDraft> emails, List<String> facts) {
    }

    public Extracted extract(String html, String domain) {
        Document doc = Jsoup.parse(html);
        doc.select("script, style, noscript").remove();
        String text = doc.body() == null ? "" : doc.body().text().replaceAll("\\s+", " ");

        Set<String> found = new LinkedHashSet<>();
        for (Element link : doc.select("a[href^=mailto:]")) {
            String href = link.attr("href").replace("mailto:", "").split("\\?")[0].trim();
            if (!href.isEmpty()) {
                found.add(href.toLowerCase(Locale.ROOT));
            }
        }
        Matcher matcher = EMAIL.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group().toLowerCase(Locale.ROOT));
        }

        List<ContactDraft> emails = new ArrayList<>();
        for (String email : found) {
            if (!(email.endsWith("@" + domain) || email.endsWith("." + domain))) {
                continue;
            }
            if (email.matches(".*\\.(png|jpe?g|svg|gif|webp)$")) {
                continue;
            }
            int index = text.indexOf(email);
            String window = index >= 0
                    ? text.substring(Math.max(0, index - 120), Math.min(text.length(), index + 120))
                    : "";
            emails.add(new ContactDraft(email, ROLE.matcher(window).find() ? "HR / Talent contact" : null));
        }

        List<String> facts = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (FactPattern pattern : FACT_PATTERNS) {
            Matcher m = pattern.pattern().matcher(text);
            if (!m.find()) {
                continue;
            }
            int index = text.indexOf(m.group());
            String snippet = text
                    .substring(Math.max(0, index - 60), Math.min(text.length(), index + 120))
                    .replaceAll("\\s+", " ")
                    .trim();
            String fact = pattern.label() + ": \"" + snippet + "\"";
            if (seen.add(fact)) {
                facts.add(fact);
            }
        }

        return new Extracted(emails, facts.size() > 3 ? facts.subList(0, 3) : facts);
    }
}
