package com.votesaathi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Provider order and response handling of AiService, with canned HTTP replies instead of the network. */
class AiServiceTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String GEMINI_OK = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Namaste from Gemini\"}]},\"finishReason\":\"STOP\"}]}";
    private static final String OPENAI_OK = "{\"choices\":[{\"message\":{\"content\":\"Hello from OpenAI\"},\"finish_reason\":\"stop\"}]}";

    /** Records each call and answers from a queue. */
    static class Fake extends AiService {
        final List<String> urls = new ArrayList<>(), bodies = new ArrayList<>();
        final List<Map<String, String>> headers = new ArrayList<>();
        final Deque<Reply> replies = new ArrayDeque<>();
        Fake(String gemini, String openai) {
            super(gemini, "gemini-2.5-flash", "https://gemini.test/v1beta", openai, "gpt-4o-mini", "https://openai.test/v1", JSON);
        }
        Fake reply(int status, String body) { replies.add(new Reply(status, body)); return this; }
        @Override Reply post(String url, Map<String, String> h, String body) {
            urls.add(url); headers.add(h); bodies.add(body);
            return replies.isEmpty() ? new Reply(500, "{}") : replies.poll();
        }
    }

    @Test
    void offWithoutKeys() {
        Fake ai = new Fake("", "  ");
        assertFalse(ai.enabled());
        assertNull(ai.complete("sys", "hi", 100));
        assertTrue(ai.urls.isEmpty());
    }

    @Test
    void geminiIsPreferredAndSendsKeyInHeader() throws Exception {
        Fake ai = new Fake("g-key", "o-key").reply(200, GEMINI_OK);
        assertEquals(List.of("Gemini (gemini-2.5-flash)", "OpenAI (gpt-4o-mini)"), ai.providers());
        assertEquals("Namaste from Gemini", ai.complete("Be brief.", "How do I vote?", 300));
        assertEquals(List.of("https://gemini.test/v1beta/models/gemini-2.5-flash:generateContent"), ai.urls);
        assertEquals("g-key", ai.headers.get(0).get("x-goog-api-key"));
        assertFalse(ai.urls.get(0).contains("g-key"), "key must not be in the URL");
        var body = JSON.readTree(ai.bodies.get(0));
        assertEquals("Be brief.", body.at("/systemInstruction/parts/0/text").asText());
        assertEquals("How do I vote?", body.at("/contents/0/parts/0/text").asText());
        assertEquals(300, body.at("/generationConfig/maxOutputTokens").asInt());
        assertEquals(0, body.at("/generationConfig/thinkingConfig/thinkingBudget").asInt());
    }

    @Test
    void fallsBackToOpenAiWhenGeminiFails() {
        Fake ai = new Fake("g-key", "o-key").reply(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}").reply(200, OPENAI_OK);
        assertEquals("Hello from OpenAI", ai.complete("sys", "q", 100));
        assertEquals(2, ai.urls.size());
        assertEquals("https://openai.test/v1/chat/completions", ai.urls.get(1));
        assertEquals("Bearer o-key", ai.headers.get(1).get("Authorization"));
    }

    @Test
    void returnsNullWhenEveryProviderFails() {
        Fake ai = new Fake("g-key", "").reply(400, "{\"error\":{\"status\":\"INVALID_ARGUMENT\"}}");
        assertNull(ai.complete("sys", "q", 100));
        assertEquals(1, ai.urls.size());
    }

    @Test
    void cachesAndScrubsBeforeSending() {
        Fake ai = new Fake("g-key", "").reply(200, GEMINI_OK);
        assertEquals("Namaste from Gemini", ai.complete("sys", "my phone 9876543210", 100));
        assertEquals("Namaste from Gemini", ai.complete("sys", "my phone 9876543210", 100));
        assertEquals(1, ai.urls.size());
        assertFalse(ai.bodies.get(0).contains("9876543210"));
    }

    @Test
    void geminiTextSkipsThoughtsAndBlockedAnswers() throws Exception {
        assertEquals("ab", AiService.geminiText(JSON.readTree(
            "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking\",\"thought\":true},{\"text\":\"a\"},{\"text\":\"b\"}]}}]}")));
        assertNull(AiService.geminiText(JSON.readTree("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"x\"}]},\"finishReason\":\"SAFETY\"}]}")));
        assertNull(AiService.geminiText(JSON.readTree("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}")));
    }
}
