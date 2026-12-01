package com.votesaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Talks to the optional Python ML service in ml/ (vote anomaly scoring and turnout prediction).
 * Set VOTESAATHI_ML_URL (default http://127.0.0.1:8001); an empty value turns it off. When the service is not
 * running or answers with an error, every method returns null and callers keep their rule-based results.
 * After a failure the service is not tried again for a minute, so pages never wait on it repeatedly.
 */
@Service
public class MlClient {
    private static final Logger log = LoggerFactory.getLogger(MlClient.class);
    private final String base;
    private final ObjectMapper json;
    private HttpClient http;
    private volatile Instant downUntil = Instant.EPOCH;

    public MlClient(@Value("${votesaathi.ml.url:http://127.0.0.1:8001}") String base, ObjectMapper json) {
        this.base = base == null ? "" : base.trim().replaceAll("/+$", "");
        this.json = json;
    }

    public boolean configured() { return !base.isEmpty(); }

    private synchronized HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build();
        return http;
    }

    private JsonNode call(String method, String path, Object body, int timeoutSeconds) {
        if (!configured() || Instant.now().isBefore(downUntil)) return null;
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(timeoutSeconds));
            if (body == null) b.GET();
            else b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            HttpResponse<String> r = client().send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) {
                log.warn("ML service {} answered HTTP {}", path, r.statusCode());
                return null;
            }
            return json.readTree(r.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            downUntil = Instant.now().plusSeconds(60);
            log.info("ML service at {} not reachable ({}); using the built-in rules for a minute", base, e.getClass().getSimpleName());
            return null;
        }
    }

    /** POST /fraud/score with {"votes": [...]}. */
    public JsonNode scoreVotes(Object votes) { return call("POST", "/fraud/score", Map.of("votes", votes), 10); }

    /** POST /turnout/predict with {"constituencies": [...]}. */
    public JsonNode predictTurnout(Object constituencies) { return call("POST", "/turnout/predict", Map.of("constituencies", constituencies), 5); }

    /** GET /health, or null when the service is off. */
    public JsonNode health() { return call("GET", "/health", null, 3); }
}
