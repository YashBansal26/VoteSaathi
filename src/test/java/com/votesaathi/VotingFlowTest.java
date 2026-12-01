package com.votesaathi;

import com.votesaathi.service.CaptchaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class VotingFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CaptchaService captchaService;
    @Autowired com.votesaathi.repo.AuthSessionRepository sessions;

    private String cap() throws Exception {
        JsonNode c = json.readTree(mvc.perform(get("/api/captcha")).andReturn().getResponse().getContentAsString());
        String id = c.get("id").asText();
        return ",\"captchaId\":\"" + id + "\",\"captcha\":\"" + captchaService.peekAnswer(id).toLowerCase() + "\"";
    }

    private JsonNode post(String url, String body, ResultMatcher expect) throws Exception { return post(url, body, null, expect); }

    private JsonNode post(String url, String body, String officer, ResultMatcher expect) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (officer != null) req.header("X-Officer-Token", officer);
        var resp = mvc.perform(req).andExpect(expect).andReturn().getResponse();
        String s = resp.getContentAsString();
        return s.isEmpty() || !String.valueOf(resp.getContentType()).contains("json") ? null : json.readTree(s);
    }

    private JsonNode getJson(String url, String officer) throws Exception {
        var req = get(url);
        if (officer != null) req.header("X-Officer-Token", officer);
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode signIn(String epic, String dob) throws Exception {
        JsonNode otp = post("/api/auth/otp", "{\"epic\":\"" + epic + "\",\"dob\":\"" + dob + "\"" + cap() + "}", status().isOk());
        return post("/api/auth/verify", "{\"sessionId\":\"" + otp.get("sessionId").asText() + "\",\"otp\":\"" + otp.get("demoOtp").asText() + "\"}", status().isOk());
    }

    private String officer(String user, String pass) throws Exception {
        return post("/api/office/login", "{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"" + cap() + "}", status().isOk()).get("token").asText();
    }

    private String ro() throws Exception { return officer("returning", "ro-test-pass"); }

    private String vote(String token, String election, int idx, ResultMatcher expect) throws Exception {
        JsonNode r = post("/api/vote", "{\"voterToken\":\"" + token + "\",\"electionId\":\"" + election + "\",\"candidateIndex\":" + idx + "}", expect);
        return r == null || r.get("receipt") == null ? null : r.get("receipt").asText();
    }

    @Test
    void voterCanVoteOncePerOpenElection() throws Exception {
        JsonNode s = signIn("NVP1024581", "1990-04-12");
        String t = s.get("voterToken").asText();
        assert s.get("otp") == null;
        // LS and VS are open by default, LB (local body) is upcoming
        String code = vote(t, "VS", 1, status().isOk());
        vote(t, "VS", 2, status().isConflict());
        vote(t, "LS", 0, status().isOk());
        vote(t, "LB", 0, status().isConflict());
        mvc.perform(get("/api/receipts/" + code)).andExpect(jsonPath("$.election").value("Vidhan Sabha Election 2026"))
            .andExpect(jsonPath("$.constituency").value("Navapur"));
        mvc.perform(get("/api/voter/session").header("X-Voter-Token", t))
            .andExpect(jsonPath("$.ballots[?(@.electionId=='VS')].voted").value(contains(true)));
        post("/api/auth/otp", "{\"epic\":\"NVP1024581\",\"dob\":\"1990-04-12\"" + cap() + "}", status().isConflict());
    }

    @Test
    void wrongDobOrOtpIsRejected() throws Exception {
        post("/api/auth/otp", "{\"epic\":\"NVP1024581\",\"dob\":\"1990-01-01\"" + cap() + "}", status().isNotFound());
        JsonNode otp = post("/api/auth/otp", "{\"epic\":\"NVP1024581\",\"dob\":\"1990-04-12\"" + cap() + "}", status().isOk());
        assert "demo".equals(otp.get("channel").asText());
        String sid = otp.get("sessionId").asText();
        for (int i = 0; i < 2; i++) post("/api/auth/verify", "{\"sessionId\":\"" + sid + "\",\"otp\":\"x\"}", status().isUnauthorized());
        post("/api/auth/verify", "{\"sessionId\":\"" + sid + "\",\"otp\":\"x\"}", status().isGone());
    }

    @Test
    void captchaRequiredAndOtpRateLimited() throws Exception {
        post("/api/auth/otp", "{\"epic\":\"NVP1024581\",\"dob\":\"1990-04-12\"}", status().isBadRequest());
        for (int i = 0; i < 5; i++)
            post("/api/auth/otp", "{\"epic\":\"RGN3072254\",\"dob\":\"1999-12-01\"" + cap() + "}", status().isOk());
        post("/api/auth/otp", "{\"epic\":\"RGN3072254\",\"dob\":\"1999-12-01\"" + cap() + "}", status().isTooManyRequests());
    }

    @Test
    void resultsSealedUntilCloseAndRolesEnforced() throws Exception {
        String t = signIn("STE2048117", "1995-08-15").get("voterToken").asText();
        vote(t, "VS", 0, status().isOk());
        mvc.perform(get("/api/elections/VS/results")).andExpect(jsonPath("$.constituencies[1].rows").doesNotExist())
            .andExpect(jsonPath("$.constituencies[1].votesCast").value(1));

        String obs = officer("observer", "ob-test-pass"), po = officer("presiding", "po-test-pass"), ro = ro();
        post("/api/office/elections/VS/poll", "{\"open\":false}", obs, status().isForbidden());
        post("/api/office/elections/VS/poll", "{\"open\":false}", po, status().isForbidden());
        post("/api/office/elections/LS/simulate", "{}", po, status().isOk());
        post("/api/office/elections/VS/poll", "{\"open\":false}", ro, status().isOk());
        mvc.perform(get("/api/elections/VS/results"))
            .andExpect(jsonPath("$.election.status").value("CLOSED"))
            .andExpect(jsonPath("$.constituencies[1].rows[0].votes").value(1))
            .andExpect(jsonPath("$.constituencies[1].outcome").value("Rohit Verma (Jan Pragati Dal) wins by 1 votes."));
        mvc.perform(get("/api/office/elections/VS/results.csv").header("X-Officer-Token", obs)).andExpect(status().isOk())
            .andExpect(content().string(startsWith("election,")));
        JsonNode d = getJson("/api/office/dashboard?election=LS", po);
        assert d.at("/results/votesCast").asLong() == 60;
        assert d.at("/hourly/hours").size() == 12;
        assert d.at("/hourly/overall/points/11/cumulativePct").asDouble() > 0;
        mvc.perform(get("/api/office/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/audit/verify")).andExpect(jsonPath("$.intact").value(true));
    }

    @Test
    void officerLockoutAndPasswordChange() throws Exception {
        for (int i = 0; i < 5; i++)
            post("/api/office/login", "{\"username\":\"observer\",\"password\":\"bad\"" + cap() + "}", status().isUnauthorized());
        post("/api/office/login", "{\"username\":\"observer\",\"password\":\"ob-test-pass\"" + cap() + "}", status().isLocked());
        String po = officer("presiding", "po-test-pass");
        post("/api/office/password", "{\"current\":\"po-test-pass\",\"next\":\"short\"}", po, status().isBadRequest());
        post("/api/office/password", "{\"current\":\"po-test-pass\",\"next\":\"new-pass-123\"}", po, status().isOk());
        officer("presiding", "new-pass-123");
    }

    @Test
    void scheduleControlsVoting() throws Exception {
        String ro = ro();
        Instant now = Instant.now();
        post("/api/office/elections/LB/schedule", "{\"start\":\"" + now.plus(2, ChronoUnit.HOURS) + "\",\"end\":\"" + now.plus(1, ChronoUnit.HOURS) + "\"}", ro, status().isBadRequest());
        post("/api/office/elections/LB/schedule", "{\"start\":\"" + now.minus(1, ChronoUnit.HOURS) + "\",\"end\":\"" + now.plus(5, ChronoUnit.HOURS) + "\"}", ro, status().isOk());
        String t = signIn("RGN3072265", "1968-07-21").get("voterToken").asText();
        vote(t, "LB", 2, status().isOk());
        post("/api/office/elections/LS/schedule", "{\"start\":\"" + now.minus(5, ChronoUnit.HOURS) + "\",\"end\":\"" + now.minus(1, ChronoUnit.HOURS) + "\"}", ro, status().isOk());
        vote(t, "LS", 0, status().isConflict());
        mvc.perform(get("/api/elections/LS/results")).andExpect(jsonPath("$.election.status").value("CLOSED"));
    }

    @Test
    void candidateProfilesBoothFinderAndSlip() throws Exception {
        mvc.perform(get("/api/elections/LS")).andExpect(jsonPath("$.constituencies[0].covers.length()").value(3))
            .andExpect(jsonPath("$.constituencies[0].candidates[1].profile.criminalCases").value(1))
            .andExpect(jsonPath("$.constituencies[0].candidates[4].profile").doesNotExist());
        JsonNode b = post("/api/booth", "{\"epic\":\"STE2048128\"" + cap() + "}", status().isOk());
        assert b.get("partNo").asInt() == 112 && b.get("serialNo").asInt() >= 1 && b.get("elections").size() == 3;
        post("/api/booth", "{\"epic\":\"ZZZ0000000\"" + cap() + "}", status().isNotFound());
        byte[] pdf = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/voter-slip")
                .contentType(MediaType.APPLICATION_JSON).content("{\"epic\":\"STE2048128\",\"dob\":\"1978-02-09\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assert new String(pdf, 0, 5).equals("%PDF-");
        post("/api/voter-slip", "{\"epic\":\"STE2048128\",\"dob\":\"1978-02-10\"}", status().isNotFound());
    }

    @Test
    void registrationApprovalIssuesEpicAndValidates() throws Exception {
        String base = "\"dob\":\"2000-05-05\",\"gender\":\"Female\",\"mobile\":\"9876543210\",\"constituencyId\":\"RGN\",\"address\":\"12 MG Road\",\"declaration\":true";
        post("/api/registrations", "{\"name\":\"R2D2 <b>\"," + base + cap() + "}", status().isBadRequest());
        post("/api/registrations", "{\"name\":\"Neha Gupta\",\"email\":\"not-an-email\"," + base + cap() + "}", status().isBadRequest());
        String ref = post("/api/registrations", "{\"name\":\"सीमा शर्मा\",\"email\":\"seema@example.com\"," + base + cap() + "}", status().isOk()).get("ref").asText();
        post("/api/office/registrations/" + ref + "/approve", "{}", officer("observer", "ob-test-pass"), status().isForbidden());
        String epic = post("/api/office/registrations/" + ref + "/approve", "{}", ro(), status().isOk()).get("epic").asText();
        mvc.perform(get("/api/registrations/" + ref)).andExpect(jsonPath("$.status").value("APPROVED")).andExpect(jsonPath("$.epic").value(epic));
        signIn(epic, "2000-05-05");
    }

    @Test
    void sessionsAreStoredHashedAndCleanedUp() throws Exception {
        String t = signIn("NVP1024581", "1990-04-12").get("voterToken").asText();
        String o = ro();
        // both sessions live in the database (so a restart keeps them), never under the raw token
        assert sessions.count() == 2;
        assert sessions.findById(t).isEmpty() && sessions.findById(o).isEmpty();
        mvc.perform(get("/api/voter/session").header("X-Voter-Token", t)).andExpect(status().isOk());
        // an officer token is not a voter token
        mvc.perform(get("/api/voter/session").header("X-Voter-Token", o)).andExpect(status().isUnauthorized());
        post("/api/office/logout", "{}", o, status().isOk());
        mvc.perform(get("/api/office/me").header("X-Officer-Token", o)).andExpect(status().isUnauthorized());
        // expired rows are removed by the clean-up job
        sessions.findAll().forEach(x -> sessions.save(new com.votesaathi.model.AuthSession(x.getTokenHash(), x.getKind(), x.getSubject(), Instant.now().minusSeconds(1))));
        assert sessions.deleteExpired(Instant.now()) == 1;
        mvc.perform(get("/api/voter/session").header("X-Voter-Token", t)).andExpect(status().isUnauthorized());
    }
}
