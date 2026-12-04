package com.outreachpilot.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.outreachpilot.support.ApiException;
import com.outreachpilot.support.Env;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Ask an OpenAI-compatible chat API for JSON. xAI Grok and Groq both speak the
 * same shape, so the key that is configured decides the provider. The caller
 * still validates whatever comes back.
 */
@Component
public class GrokClient {

    private static final String XAI_ENDPOINT = "https://api.x.ai/v1/chat/completions";
    private static final String GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    private static final String GROQ_DEFAULT_MODEL = "openai/gpt-oss-120b";

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public GrokClient(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public JsonNode json(String system, String user, int retries) {
        String provider = Env.aiProvider();
        if (provider.isEmpty()) {
            throw new ApiException(
                    "grok_not_configured",
                    "No AI key is set. Add XAI_API_KEY (xAI) or GROQ_API_KEY (Groq) to .env.local.",
                    409);
        }
        boolean groq = "groq".equals(provider);
        String label = groq ? "Groq" : "Grok";
        String endpoint = groq ? GROQ_ENDPOINT : XAI_ENDPOINT;
        String apiKey = Env.get(groq ? "GROQ_API_KEY" : "XAI_API_KEY", "");
        String model = groq
                ? Env.get("GROQ_MODEL", GROQ_DEFAULT_MODEL)
                : Env.get("GROK_MODEL", "");
        if (model.isEmpty()) {
            throw new ApiException(
                    "grok_model_missing",
                    "GROK_MODEL is not set. Copy the model name from your xAI console.",
                    409);
        }

        String lastError = "unknown error";
        for (int attempt = 0; attempt <= retries; attempt++) {
            try {
                ObjectNode payload = mapper.createObjectNode();
                payload.put("model", model);
                payload.put("temperature", 0.4);
                ArrayNode messages = payload.putArray("messages");
                messages.addObject()
                        .put("role", "system")
                        .put("content", system + "\nReturn ONLY valid JSON. No markdown fences.");
                messages.addObject().put("role", "user").put("content", user);

                HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(30))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + apiKey)
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                        .build();

                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 != 2) {
                    String body = response.body() == null ? "" : response.body();
                    if (body.length() > 300) {
                        body = body.substring(0, 300);
                    }
                    // Configuration and auth errors will not fix themselves on retry.
                    if (List.of(400, 401, 403, 404).contains(response.statusCode())) {
                        throw new ApiException("grok_error",
                                label + " " + response.statusCode() + ": " + body, 502);
                    }
                    throw new IllegalStateException(
                            label + " " + response.statusCode() + ": " + body);
                }

                JsonNode root = mapper.readTree(response.body());
                String raw = root.path("choices").path(0).path("message").path("content")
                        .asText("")
                        .replace("```json", "")
                        .replace("```", "")
                        .trim();
                int start = raw.indexOf('{');
                int end = raw.lastIndexOf('}');
                if (start < 0 || end <= start) {
                    throw new IllegalStateException(label + " returned no JSON object");
                }
                return mapper.readTree(raw.substring(start, end + 1));
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                lastError = e.getMessage() == null ? "unknown error" : e.getMessage();
                if (attempt == retries) {
                    break;
                }
                try {
                    Thread.sleep(800L * (attempt + 1));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw new ApiException("grok_failed",
                label + " did not return usable JSON: " + lastError, 502);
    }

    public JsonNode json(String system, String user) {
        return json(system, user, 2);
    }
}
