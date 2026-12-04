package com.outreachpilot.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outreachpilot.support.Env;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Search API when configured, otherwise a clearly labelled demo dataset so the workflow
 * can be walked end to end without keys. Demo domains use the reserved .example.com
 * suffix, so nothing is contactable by accident.
 */
@Service
public class DiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(DiscoveryService.class);

    private static final List<String[]> DEMO_COMPANIES = List.of(
            new String[]{"Aurora Pay", "aurorapay", "Payments orchestration for marketplaces and platforms."},
            new String[]{"Tallyline", "tallyline", "Reconciliation and ledger tooling for finance teams."},
            new String[]{"StackBridge", "stackbridge", "Cloud delivery partner with large engineering teams."},
            new String[]{"ClearSettle", "clearsettle", "Settlement infrastructure for small lenders."},
            new String[]{"LoopMetrics", "loopmetrics", "Risk analytics platform for digital lenders."},
            new String[]{"Vertex Labs", "vertexlabs", "Product engineering studio for fintech clients."});

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public DiscoveryService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public record Candidate(String name, String domain, String website, String summary, String source) {
    }

    public record DiscoveryResult(List<Candidate> candidates, String mode, List<String> queries) {
    }

    public DiscoveryResult searchCompanies(String industry, String location, int limit) {
        String where = location == null || location.isBlank() ? "" : location.trim();
        List<String> queries = List.of(
                (industry + " companies " + where).trim(),
                ("top " + industry + " startups " + where).trim(),
                (industry + " companies hiring software engineers " + where).trim());

        if (!Env.hasSearchApi()) {
            List<Candidate> demo = demoCandidates(industry, location);
            return new DiscoveryResult(demo.subList(0, Math.min(limit, demo.size())), "demo", queries);
        }

        Map<String, Candidate> seen = new LinkedHashMap<>();
        for (String query : queries) {
            try {
                Map<String, Object> payload = Map.of("q", query, "num", 10);
                HttpRequest request = HttpRequest.newBuilder(URI.create(Env.get("SEARCH_API_URL", "")))
                        .timeout(Duration.ofSeconds(12))
                        .header("X-API-KEY", Env.get("SEARCH_API_KEY", ""))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 != 2) {
                    continue;
                }
                JsonNode organic = mapper.readTree(response.body()).path("organic");
                for (JsonNode result : organic) {
                    String link = result.path("link").asText("");
                    if (link.isEmpty()) {
                        continue;
                    }
                    String domain = Domains.rootDomain(link);
                    if (domain == null || seen.containsKey(domain)) {
                        continue;
                    }
                    seen.put(domain, new Candidate(
                            Domains.guessName(result.path("title").asText(""), domain),
                            domain,
                            "https://" + domain,
                            result.path("snippet").asText(""),
                            link));
                    if (seen.size() >= limit) {
                        return new DiscoveryResult(new ArrayList<>(seen.values()), "live", queries);
                    }
                }
            } catch (Exception e) {
                // A failed query should not abort the others.
                log.warn("Search query failed: {}", e.getMessage());
            }
        }
        return new DiscoveryResult(new ArrayList<>(seen.values()), "live", queries);
    }

    private List<Candidate> demoCandidates(String industry, String location) {
        List<Candidate> out = new ArrayList<>();
        for (String[] company : DEMO_COMPANIES) {
            String source = "demo://" + company[1]
                    + "?industry=" + encode(industry)
                    + "&location=" + encode(location == null ? "" : location);
            out.add(new Candidate(
                    company[0],
                    company[1] + ".example.com",
                    "https://" + company[1] + ".example.com",
                    company[2],
                    source));
        }
        return out;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
