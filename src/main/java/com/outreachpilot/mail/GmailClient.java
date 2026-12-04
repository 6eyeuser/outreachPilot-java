package com.outreachpilot.mail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The Gmail REST API over plain HTTP: no SDK, no extra dependency. */
@Component
public class GmailClient {

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String API = "https://gmail.googleapis.com/gmail/v1/users/me";

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private String cachedToken;
    private long cachedUntil;

    public GmailClient(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public record Sent(String messageId, String threadId) {
    }

    public record ThreadMessage(String id, String snippet, Map<String, String> headers) {
        public String header(String name) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue();
                }
            }
            return "";
        }
    }

    public Sent send(String to, String subject, String body, String threadId, String unsubUrl) {
        String raw = String.join("\r\n",
                "From: " + Encode.header(Env.senderName()) + " <" + Env.senderEmail() + ">",
                "To: " + to,
                "Subject: =?UTF-8?B?" + Base64.getEncoder()
                        .encodeToString(subject.getBytes(StandardCharsets.UTF_8)) + "?=",
                "List-Unsubscribe: <" + unsubUrl + ">",
                "List-Unsubscribe-Post: List-Unsubscribe=One-Click",
                "MIME-Version: 1.0",
                "Content-Type: text/plain; charset=UTF-8",
                "Content-Transfer-Encoding: 8bit",
                "",
                body);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw", Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8)));
        if (threadId != null && !threadId.isBlank()) {
            payload.put("threadId", threadId);
        }

        JsonNode response = call("POST", API + "/messages/send", payload);
        return new Sent(response.path("id").asText(""), response.path("threadId").asText(""));
    }

    public List<ThreadMessage> thread(String threadId) {
        String path = API + "/threads/" + URLEncoder.encode(threadId, StandardCharsets.UTF_8)
                + "?format=metadata&metadataHeaders=From&metadataHeaders=To&metadataHeaders=Subject";
        JsonNode response = call("GET", path, null);
        List<ThreadMessage> out = new ArrayList<>();
        for (JsonNode message : response.path("messages")) {
            Map<String, String> headers = new LinkedHashMap<>();
            for (JsonNode header : message.path("payload").path("headers")) {
                headers.put(header.path("name").asText(""), header.path("value").asText(""));
            }
            out.add(new ThreadMessage(
                    message.path("id").asText(""),
                    message.path("snippet").asText(""),
                    headers));
        }
        return out;
    }

    private JsonNode call(String method, String url, Object payload) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + accessToken());
            if (payload == null) {
                builder.GET();
            } else {
                builder.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(
                                mapper.writeValueAsString(payload)));
            }
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new ApiException("gmail_error",
                        "Gmail " + response.statusCode() + ": " + trim(response.body()), 502);
            }
            return mapper.readTree(response.body());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("gmail_error",
                    "Gmail request failed: " + (e.getMessage() == null ? "unknown" : e.getMessage()), 502);
        }
    }

    private synchronized String accessToken() throws Exception {
        if (cachedToken != null && System.currentTimeMillis() < cachedUntil) {
            return cachedToken;
        }
        if (!Env.hasGmail()) {
            throw new ApiException("gmail_not_configured",
                    "Gmail credentials are missing. Set GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET "
                            + "and GOOGLE_REFRESH_TOKEN.",
                    409);
        }
        String form = "grant_type=refresh_token"
                + "&client_id=" + enc(Env.get("GOOGLE_CLIENT_ID", ""))
                + "&client_secret=" + enc(Env.get("GOOGLE_CLIENT_SECRET", ""))
                + "&refresh_token=" + enc(Env.get("GOOGLE_REFRESH_TOKEN", ""));

        HttpRequest request = HttpRequest.newBuilder(URI.create(TOKEN_URL))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new ApiException("gmail_not_configured",
                    "Google refused the refresh token: " + trim(response.body()), 409);
        }
        JsonNode json = mapper.readTree(response.body());
        cachedToken = json.path("access_token").asText("");
        cachedUntil = System.currentTimeMillis() + (json.path("expires_in").asLong(3600) - 60) * 1000;
        return cachedToken;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trim(String value) {
        if (value == null) {
            return "";
        }
        return value.length() > 300 ? value.substring(0, 300) : value;
    }

    /** RFC 2047 encoding for a display name with non-ASCII characters. */
    private static final class Encode {
        static String header(String value) {
            if (value == null || value.chars().allMatch(c -> c < 128)) {
                return value == null ? "" : value;
            }
            return "=?UTF-8?B?" + Base64.getEncoder()
                    .encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "?=";
        }
    }
}
