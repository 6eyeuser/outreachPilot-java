package com.outreachpilot.enrichment;

import com.outreachpilot.support.Env;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Fetch a public HTML page, or null when blocked, slow or non-HTML. */
@Component
public class PageFetcher {

    private static final Logger log = LoggerFactory.getLogger(PageFetcher.class);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Map<String, RobotsTxt> robotsCache = new ConcurrentHashMap<>();

    private String userAgent() {
        return "OutreachPilotDemo/0.1 (+contact: " + Env.senderEmail() + ")";
    }

    public String fetch(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (RuntimeException e) {
            return null;
        }
        String origin = uri.getScheme() + "://" + uri.getAuthority();
        RobotsTxt robots = robots(origin);
        if (robots != null && !robots.allowed(uri.getRawPath())) {
            log.info("robots.txt disallows {}", url);
            return null;
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", userAgent())
                    .header("Accept", "text/html")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                return null;
            }
            String contentType = response.headers().firstValue("content-type").orElse("");
            if (!contentType.contains("text/html")) {
                return null;
            }
            String body = response.body();
            return body.length() > 400_000 ? body.substring(0, 400_000) : body;
        } catch (Exception e) {
            return null;
        }
    }

    private RobotsTxt robots(String origin) {
        return robotsCache.computeIfAbsent(origin, key -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(key + "/robots.txt"))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", userAgent())
                        .GET()
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                return response.statusCode() / 100 == 2 ? RobotsTxt.parse(response.body()) : null;
            } catch (Exception e) {
                return null;
            }
        });
    }
}
