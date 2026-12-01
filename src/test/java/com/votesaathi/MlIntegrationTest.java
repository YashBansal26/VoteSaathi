package com.votesaathi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.votesaathi.service.CaptchaService;
import com.votesaathi.service.MlClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The app uses the ML service when it answers, never sends EPIC numbers to it, and falls back when it is off. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class MlIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CaptchaService captchaService;
    @MockitoBean MlClient ml;

    private JsonNode call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req) throws Exception {
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String cap() throws Exception {
        String id = call(get("/api/captcha")).get("id").asText();
        return ",\"captchaId\":\"" + id + "\",\"captcha\":\"" + captchaService.peekAnswer(id) + "\"";
    }

    private String officer() throws Exception {
        return call(post("/api/office/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"returning\",\"password\":\"ro-test-pass\"" + cap() + "}")).get("token").asText();
    }

    private void voteAs(String epic, String dob) throws Exception {
        JsonNode otp = call(post("/api/auth/otp").contentType(MediaType.APPLICATION_JSON).content("{\"epic\":\"" + epic + "\",\"dob\":\"" + dob + "\"" + cap() + "}"));
        String t = call(post("/api/auth/verify").contentType(MediaType.APPLICATION_JSON)
            .content("{\"sessionId\":\"" + otp.get("sessionId").asText() + "\",\"otp\":\"" + otp.get("demoOtp").asText() + "\"}")).get("voterToken").asText();
        call(post("/api/vote").contentType(MediaType.APPLICATION_JSON).content("{\"voterToken\":\"" + t + "\",\"electionId\":\"VS\",\"candidateIndex\":0}"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void mlAlertsAndPriorAreUsedWithoutSendingEpics() throws Exception {
        when(ml.configured()).thenReturn(true);
        when(ml.scoreVotes(any())).thenReturn(json.readTree("{\"model\":\"IsolationForest\",\"threshold\":0.6,\"scored\":2,\"flagged\":1,"
            + "\"results\":[{\"vote_id\":\"v0\",\"score\":0.9,\"anomaly\":true,\"reasons\":[\"many votes from one device\"]},{\"vote_id\":\"v1\",\"score\":0.1,\"anomaly\":false,\"reasons\":[]}]}"));
        when(ml.predictTurnout(any())).thenReturn(json.readTree("{\"version\":\"1\",\"results\":["
            + "{\"id\":\"NVP\",\"predicted_pct\":66,\"low_pct\":60,\"high_pct\":72,\"model\":\"gb\"},"
            + "{\"id\":\"STE\",\"predicted_pct\":66,\"low_pct\":60,\"high_pct\":72,\"model\":\"gb\"},"
            + "{\"id\":\"RGN\",\"predicted_pct\":66,\"low_pct\":60,\"high_pct\":72,\"model\":\"gb\"}]}"));
        voteAs("NVP1024581", "1990-04-12");
        voteAs("STE2048117", "1995-08-15");

        JsonNode f = call(get("/api/office/fraud?election=VS").header("X-Officer-Token", officer()));
        assertEquals("IsolationForest", f.get("mlModel").asText());
        assertTrue(f.get("alerts").toString().contains("ML_ANOMALY"), f.toString());
        assertTrue(f.get("alerts").toString().contains("many votes from one device"));

        ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
        verify(ml).scoreVotes(sent.capture());
        String body = json.writeValueAsString(sent.getValue());
        assertFalse(body.contains("NVP1024581") || body.contains("STE2048117"), body);
        assertEquals(2, ((List<Map<String, Object>>) sent.getValue()).size());

        JsonNode fc = call(get("/api/elections/VS/forecast"));
        assertEquals(66.0, fc.at("/mlPrior/pct").asDouble(), 0.01);
    }

    @Test
    void mlOffMeansRulesOnly() throws Exception {
        when(ml.configured()).thenReturn(true);
        when(ml.scoreVotes(any())).thenReturn(null); // service down
        when(ml.predictTurnout(any())).thenReturn(null);
        voteAs("RGN3072254", "1999-12-01");
        JsonNode f = call(get("/api/office/fraud?election=VS").header("X-Officer-Token", officer()));
        assertTrue(f.get("mlModel").isNull());
        assertTrue(call(get("/api/elections/VS/forecast")).get("mlPrior").isNull());
    }
}
