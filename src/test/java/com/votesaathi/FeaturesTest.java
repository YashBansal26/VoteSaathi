package com.votesaathi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.votesaathi.service.BoothSyncService;
import com.votesaathi.service.CaptchaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.hamcrest.Matchers.*;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The vote ledger, booth sync, import, duplicates, face check, fraud alerts, map, forecast, chatbot and summaries. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class FeaturesTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CaptchaService captchaService;
    @Autowired JdbcTemplate jdbc;

    private String cap() throws Exception {
        JsonNode c = json.readTree(mvc.perform(get("/api/captcha")).andReturn().getResponse().getContentAsString());
        String id = c.get("id").asText();
        return ",\"captchaId\":\"" + id + "\",\"captcha\":\"" + captchaService.peekAnswer(id) + "\"";
    }

    private JsonNode post(String url, String body, String officer, String voter, ResultMatcher expect) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (officer != null) req.header("X-Officer-Token", officer);
        if (voter != null) req.header("X-Voter-Token", voter);
        var resp = mvc.perform(req).andExpect(expect).andReturn().getResponse();
        String s = resp.getContentAsString(StandardCharsets.UTF_8);
        return s.isEmpty() || !String.valueOf(resp.getContentType()).contains("json") ? null : json.readTree(s);
    }

    private JsonNode getJson(String url, String officer) throws Exception {
        var req = get(url);
        if (officer != null) req.header("X-Officer-Token", officer);
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String officer(String user, String pass) throws Exception {
        return post("/api/office/login", "{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"" + cap() + "}", null, null, status().isOk()).get("token").asText();
    }

    private String ro() throws Exception { return officer("returning", "ro-test-pass"); }

    private JsonNode signIn(String epic, String dob) throws Exception {
        JsonNode otp = post("/api/auth/otp", "{\"epic\":\"" + epic + "\",\"dob\":\"" + dob + "\"" + cap() + "}", null, null, status().isOk());
        return post("/api/auth/verify", "{\"sessionId\":\"" + otp.get("sessionId").asText() + "\",\"otp\":\"" + otp.get("demoOtp").asText() + "\"}", null, null, status().isOk());
    }

    private String vote(String token, String election, int idx, ResultMatcher expect) throws Exception {
        JsonNode r = post("/api/vote", "{\"voterToken\":\"" + token + "\",\"electionId\":\"" + election + "\",\"candidateIndex\":" + idx + "}", null, null, expect);
        return r == null || r.get("receipt") == null ? null : r.get("receipt").asText();
    }

    private JsonNode upload(String kind, String name, byte[] data, boolean commit, String officer, ResultMatcher expect) throws Exception {
        String s = mvc.perform(multipart("/api/office/import/" + kind).file(new MockMultipartFile("file", name, "text/csv", data))
                .param("commit", String.valueOf(commit)).header("X-Officer-Token", officer))
            .andExpect(expect).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(s);
    }

    @Test
    void everyVoteIsInTheLedgerAndTamperingIsDetected() throws Exception {
        String t = signIn("NVP1024581", "1990-04-12").get("voterToken").asText();
        String code = vote(t, "VS", 0, status().isOk());
        post("/api/office/elections/LS/simulate", "{}", ro(), null, status().isOk());
        JsonNode l = getJson("/api/ledger", null);
        assertTrue(l.at("/check/intact").asBoolean());
        assertTrue(l.at("/check/countsMatch").asBoolean());
        assertEquals(61, l.at("/check/blocks").asLong());
        mvc.perform(get("/api/ledger/receipt/" + code.toLowerCase())).andExpect(status().isOk())
            .andExpect(jsonPath("$.seq").value(1)).andExpect(jsonPath("$.channel").value("ONLINE"))
            .andExpect(jsonPath("$.receiptHash").value(not(containsString(code))));
        mvc.perform(get("/api/ledger/receipt/0000-0000-0000")).andExpect(status().isNotFound());
        assertEquals(61, getJson("/api/ledger/blocks?after=0&size=100", null).size());
        assertEquals(1, getJson("/api/ledger/blocks?after=60&size=100", null).size());

        jdbc.update("update ledger_entry set constituency_id = 'STE' where seq = 1"); // someone edits a block
        JsonNode bad = getJson("/api/ledger", null);
        assertFalse(bad.at("/check/intact").asBoolean());
        assertEquals(1, bad.at("/check/brokenAt").asLong());
        JsonNode fraud = getJson("/api/office/fraud?election=VS", ro());
        assertTrue(fraud.toString().contains("\"kind\":\"LEDGER\""));
    }

    @Test
    void ballotDeletedBehindTheLedgerIsNoticed() throws Exception {
        String t = signIn("STE2048117", "1995-08-15").get("voterToken").asText();
        vote(t, "VS", 1, status().isOk());
        jdbc.update("delete from ballot");
        JsonNode l = getJson("/api/ledger", null);
        assertTrue(l.at("/check/intact").asBoolean());
        assertFalse(l.at("/check/countsMatch").asBoolean());
    }

    @Test
    void offlineBoothSyncIsSignedRepeatSafeAndRefusesDoubleVotes() throws Exception {
        String po = officer("presiding", "po-test-pass");
        post("/api/office/booth-kits", "{\"electionId\":\"VS\",\"acId\":\"NVP\",\"booth\":0}", officer("observer", "ob-test-pass"), null, status().isForbidden());
        JsonNode kit = post("/api/office/booth-kits", "{\"electionId\":\"VS\",\"acId\":\"NVP\",\"booth\":0}", po, null, status().isOk());
        String kitId = kit.get("kitId").asText(), secret = kit.get("secret").asText();
        List<String> roll = json.convertValue(kit.get("voters").findValuesAsText("epic"), List.class);
        assertTrue(roll.contains("NVP1024581") && roll.contains("NVP1024603") && !roll.contains("NVP1024592")); // booth 0 only

        // NVP1024603 votes online first; the booth then tries to count them again
        vote(signIn("NVP1024603", "2001-01-26").get("voterToken").asText(), "VS", 3, status().isOk());
        long now = Instant.now().toEpochMilli();
        var votes = List.of(new BoothSyncService.OfflineBallot("vote-aaaa-0001", "NVP1024581", 2, now - 60_000),
            new BoothSyncService.OfflineBallot("vote-aaaa-0002", "NVP1024603", 1, now - 30_000),
            new BoothSyncService.OfflineBallot("vote-aaaa-0003", "NVP1024592", 1, now - 20_000),      // another booth
            new BoothSyncService.OfflineBallot("vote-aaaa-0004", "STE2048117", 1, now + 3_600_000));  // in the future
        String sig = BoothSyncService.sign(secret, BoothSyncService.canonical(kitId, votes));
        String body = json.writeValueAsString(new BoothSyncService.SyncRequest(kitId, votes, sig));

        post("/api/booth-sync", json.writeValueAsString(new BoothSyncService.SyncRequest(kitId, votes, sig.replace('a', 'b').replace('0', '1'))), null, null, status().isUnauthorized());
        JsonNode r = post("/api/booth-sync", body, null, null, status().isOk());
        assertEquals(1, r.get("accepted").asInt());
        assertEquals(3, r.get("rejected").asInt());
        assertEquals("ACCEPTED", r.at("/outcomes/0/status").asText());
        assertEquals("REJECTED_ALREADY_VOTED", r.at("/outcomes/1/status").asText());
        assertEquals("REJECTED_NOT_ON_ROLL", r.at("/outcomes/2/status").asText());
        String receipt = r.at("/outcomes/0/receipt").asText();

        JsonNode again = post("/api/booth-sync", body, null, null, status().isOk()); // connection dropped, device sends again
        assertEquals(receipt, again.at("/outcomes/0/receipt").asText());
        mvc.perform(get("/api/receipts/" + receipt)).andExpect(jsonPath("$.constituency").value("Navapur"));
        mvc.perform(get("/api/ledger/receipt/" + receipt)).andExpect(jsonPath("$.channel").value("BOOTH"));
        JsonNode sess = signIn("STE2048128", "1978-02-09");
        assertNotNull(sess);
        post("/api/auth/otp", "{\"epic\":\"NVP1024581\",\"dob\":\"1990-04-12\"" + cap() + "}", null, null, status().isOk()); // LS still open for them
        JsonNode d = getJson("/api/office/dashboard?election=VS", po);
        assertEquals(2, d.at("/results/votesCast").asLong());

        String ro = ro();
        post("/api/office/booth-kits/" + kitId + "/revoke", "{}", ro, null, status().isOk());
        var late = List.of(new BoothSyncService.OfflineBallot("vote-aaaa-0009", "NVP1024581", 0, now));
        post("/api/booth-sync", json.writeValueAsString(new BoothSyncService.SyncRequest(kitId, late,
            BoothSyncService.sign(secret, BoothSyncService.canonical(kitId, late)))), null, null, status().isForbidden());
        assertTrue(getJson("/api/ledger", null).at("/check/countsMatch").asBoolean());
    }

    @Test
    void bulkImportOfElectorsPreviewsChecksAndSkipsDuplicates() throws Exception {
        String ro = ro();
        String csv = "Name,Date of Birth,Mobile,Constituency,Booth,Email\n"
            + "Kiran Patel,1994-07-19,9876501234,NVP,1,kiran@example.com\n"
            + "\"Suresh Yadav\",15-02-1987,+91 91234 05678,Sitapura East,113,\n"
            + "Aarav Sharmaa,1990-04-12,9000000001,NVP,,\n"     // same person as sample NVP1024581
            + "Kiran Patel,1994-07-19,9876501234,NVP,1,\n"       // repeated in the file
            + "Too Young,2015-01-01,9876500000,NVP,,\n"
            + "Bad Place,1980-01-01,9876500001,XYZ,,\n";
        upload("voters", "roll.csv", csv.getBytes(StandardCharsets.UTF_8), true, officer("presiding", "po-test-pass"), status().isForbidden());
        JsonNode p = upload("voters", "roll.csv", csv.getBytes(StandardCharsets.UTF_8), false, ro, status().isOk());
        assertEquals(2, p.get("added").asInt());
        assertEquals(2, p.get("skipped").asInt());
        assertEquals(2, p.get("errors").asInt());
        assertFalse(p.get("committed").asBoolean());
        long before = getJson("/api/stats", null).get("electors").asLong();
        assertEquals(9, before);
        JsonNode c = upload("voters", "roll.csv", csv.getBytes(StandardCharsets.UTF_8), true, ro, status().isOk());
        assertEquals(2, c.get("added").asInt());
        assertEquals(11, getJson("/api/stats", null).get("electors").asLong());
        assertTrue(c.at("/results/1/detail").asText().startsWith("Added as STE"));
        String epic = c.at("/results/0/detail").asText().substring(9, 19);
        signIn(epic, "1994-07-19");
        upload("voters", "x.csv", "foo,bar\n1,2\n".getBytes(), false, ro, status().isBadRequest());
    }

    /** A real (minimal) .xlsx: shared strings, an inline string and a date-formatted number. */
    static byte[] xlsx() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            String[][] files = {
                {"xl/workbook.xml", "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Roll\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"},
                {"xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>"},
                {"xl/styles.xml", "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><cellXfs count=\"2\"><xf numFmtId=\"0\"/><xf numFmtId=\"14\"/></cellXfs></styleSheet>"},
                {"xl/sharedStrings.xml", "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>name</t></si><si><t>dob</t></si><si><t>mobile</t></si><si><t>constituency</t></si><si><t>Meena Kumari</t></si><si><t>RGN</t></si></sst>"},
                {"xl/worksheets/sheet1.xml", "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                    + "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c><c r=\"C1\" t=\"s\"><v>2</v></c><c r=\"D1\" t=\"s\"><v>3</v></c></row>"
                    + "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>4</v></c><c r=\"B2\" s=\"1\"><v>33604</v></c><c r=\"C2\"><v>9812345670</v></c><c r=\"D2\" t=\"s\"><v>5</v></c></row>"
                    + "<row r=\"3\"><c r=\"A3\" t=\"inlineStr\"><is><t>Rohan Mehta</t></is></c><c r=\"B3\" t=\"inlineStr\"><is><t>1999-09-09</t></is></c><c r=\"C3\"><v>9812345671</v></c><c r=\"D3\" t=\"inlineStr\"><is><t>41</t></is></c></row>"
                    + "</sheetData></worksheet>"}};
            for (String[] f : files) { z.putNextEntry(new ZipEntry(f[0])); z.write(f[1].getBytes(StandardCharsets.UTF_8)); z.closeEntry(); }
        }
        return out.toByteArray();
    }

    @Test
    void bulkImportReadsExcelWorkbooks() throws Exception {
        String ro = ro();
        JsonNode r = upload("voters", "roll.xlsx", xlsx(), true, ro, status().isOk());
        assertEquals(2, r.get("added").asInt(), r.toString());
        String epic = r.at("/results/0/detail").asText().substring(9, 19);
        signIn(epic, "1992-01-01"); // Excel day 33604 = 1 Jan 1992
        upload("voters", "old.xls", new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, 0x0E}, false, ro, status().isBadRequest());
    }

    @Test
    void candidatesCanBeImportedOnlyBeforePolling() throws Exception {
        String ro = ro();
        JsonNode r = upload("candidates", "c.csv", com.votesaathi.service.ImportService.template(com.votesaathi.service.ImportService.Kind.CANDIDATES)
            .getBytes(StandardCharsets.UTF_8), true, ro, status().isOk());
        assertEquals(2, r.get("added").asInt(), r.toString());
        mvc.perform(get("/api/elections/LB")).andExpect(jsonPath("$.constituencies[0].candidates[3].name").value("Ritu Sharma"))
            .andExpect(jsonPath("$.constituencies[0].candidates[4].name").value("NOTA"))
            .andExpect(jsonPath("$.constituencies[0].candidates[3].party.symbol").value("tree"));
        String vsRow = "election,constituency,name,party,symbol,age\nVS,NVP,New Person,Independent,tree,40\nLB,W04,Other Person,Independent,tree,40\nLB,W11,Third Person,Independent,lotus,40\n";
        JsonNode bad = upload("candidates", "c.csv", vsRow.getBytes(), true, ro, status().isOk());
        assertEquals(0, bad.get("added").asInt());
        assertThat(bad.at("/results/0/detail").asText(), containsString("before polling starts"));
        assertThat(bad.at("/results/1/detail").asText(), containsString("already has the tree symbol"));
        assertThat(bad.at("/results/2/detail").asText(), containsString("Unknown symbol"));
        mvc.perform(get("/api/office/import/candidates/template")).andExpect(status().isOk()).andExpect(content().string(startsWith("election,")));
    }

    @Test
    void duplicateElectorsAreFlagged() throws Exception {
        String ro = ro();
        String base = "\"gender\":\"Male\",\"constituencyId\":\"STE\",\"address\":\"5 Ring Road\",\"declaration\":true";
        // "Kaur Gurpreet" with day and month of birth swapped, and a spelling variant of Rahul Das with a new mobile
        String ref1 = post("/api/registrations", "{\"name\":\"Kaur Gurpreet\",\"dob\":\"1978-09-02\",\"mobile\":\"9811111111\"," + base + cap() + "}", null, null, status().isOk()).get("ref").asText();
        String ref2 = post("/api/registrations", "{\"name\":\"Rahool Daas\",\"dob\":\"2003-06-30\",\"mobile\":\"9822222222\"," + base + cap() + "}", null, null, status().isOk()).get("ref").asText();
        String ref3 = post("/api/registrations", "{\"name\":\"Completely Different\",\"dob\":\"2001-02-03\",\"mobile\":\"9833333333\"," + base + cap() + "}", null, null, status().isOk()).get("ref").asText();
        JsonNode d = getJson("/api/office/dashboard", ro);
        String apps = d.get("pendingApplications").toString();
        assertThat(apps, containsString("Possible duplicate of STE2048128"));
        assertThat(apps, containsString("Possible duplicate of STE2048139"));
        for (String r : List.of(ref1, ref2, ref3)) post("/api/office/registrations/" + r + "/approve", "{}", ro, null, status().isOk());
        JsonNode scan = getJson("/api/office/duplicates", ro);
        assertEquals(12, scan.get("checked").asInt());
        String m = scan.get("matches").toString();
        assertThat(m, containsString("STE2048128"));
        assertThat(m, containsString("STE2048139"));
        assertThat(m, not(containsString("Completely Different")));
        assertThat(m, containsString("SAME_PERSON"));
        assertThat(m, containsString("DOB_SWAPPED"));
    }

    private static String vec(double base) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 128; i++) sb.append(i == 0 ? "" : ",").append(Math.sin(i * 0.7 + base) * 0.1);
        return sb.append("]").toString();
    }

    @Test
    void registeredPhotoMeansFaceCheckBeforeVoting() throws Exception {
        String ro = ro();
        String photo = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8U";
        String ref = post("/api/registrations", "{\"name\":\"Nisha Verma\",\"dob\":\"1996-03-04\",\"gender\":\"Female\",\"mobile\":\"9844444444\",\"constituencyId\":\"RGN\","
            + "\"address\":\"7 Lake View\",\"declaration\":true,\"photo\":\"" + photo + "\",\"faceDescriptor\":" + vec(0) + cap() + "}", null, null, status().isOk()).get("ref").asText();
        post("/api/registrations", "{\"name\":\"Bad Photo\",\"dob\":\"1996-03-04\",\"gender\":\"Female\",\"mobile\":\"9844444445\",\"constituencyId\":\"RGN\","
            + "\"address\":\"7 Lake View\",\"declaration\":true,\"photo\":\"javascript:alert(1)\"" + cap() + "}", null, null, status().isBadRequest());
        JsonNode d = getJson("/api/office/dashboard", ro);
        assertThat(d.get("pendingApplications").toString(), containsString("data:image/jpeg"));
        assertThat(d.get("pendingApplications").toString(), not(containsString("faceDescriptor")));
        String epic = post("/api/office/registrations/" + ref + "/approve", "{}", ro, null, status().isOk()).get("epic").asText();

        JsonNode s = signIn(epic, "1996-03-04");
        assertEquals("PENDING", s.get("face").asText());
        String t = s.get("voterToken").asText();
        vote(t, "VS", 0, status().isForbidden());
        JsonNode wrong = post("/api/voter/face", "{\"descriptor\":" + vec(2) + "}", null, t, status().isOk());
        assertFalse(wrong.get("matched").asBoolean());
        assertEquals(2, wrong.get("triesLeft").asInt());
        post("/api/voter/face", "{\"descriptor\":[1,2,3]}", null, t, status().isBadRequest());
        JsonNode right = post("/api/voter/face", "{\"descriptor\":" + vec(0.01) + "}", null, t, status().isOk());
        assertTrue(right.get("matched").asBoolean());
        vote(t, "VS", 0, status().isOk());

        // three misses end the session; skipping is allowed (and logged) when the check is optional
        JsonNode s2 = signIn(epic, "1996-03-04");
        String t2 = s2.get("voterToken").asText();
        post("/api/voter/face", "{\"descriptor\":" + vec(2) + "}", null, t2, status().isOk());
        post("/api/voter/face", "{\"descriptor\":" + vec(2) + "}", null, t2, status().isOk());
        post("/api/voter/face", "{\"descriptor\":" + vec(2) + "}", null, t2, status().isForbidden());
        String t3 = signIn(epic, "1996-03-04").get("voterToken").asText();
        assertEquals("SKIPPED", post("/api/voter/face/skip", "{\"reason\":\"no camera\"}", null, t3, status().isOk()).get("face").asText());
        vote(t3, "LS", 1, status().isOk());
        // sample electors have no photo, so no face step
        assertEquals("NONE", signIn("RGN3072254", "1999-12-01").get("face").asText());
    }

    @Test
    void fraudChecksMapForecastAndSummaries() throws Exception {
        String ro = ro();
        post("/api/office/elections/VS/simulate", "{}", ro, null, status().isOk());
        JsonNode f = getJson("/api/office/fraud?election=VS&includeTest=true", ro);
        assertEquals(60, f.get("votesChecked").asLong());
        assertEquals(0, getJson("/api/office/fraud?election=VS", ro).get("votesChecked").asLong());
        mvc.perform(get("/api/office/fraud")).andExpect(status().isUnauthorized());

        JsonNode fc = getJson("/api/elections/VS/forecast", null);
        assertEquals("OPEN", fc.get("status").asText());
        double now = fc.get("nowPct").asDouble(), pred = fc.get("predictedPct").asDouble();
        assertTrue(pred >= now && pred <= 100, fc.toString());
        assertTrue(fc.get("lowPct").asDouble() <= pred && pred <= fc.get("highPct").asDouble());
        assertEquals("UPCOMING", getJson("/api/elections/LB/forecast", null).get("status").asText());

        JsonNode open = getJson("/api/map/VS", null);
        assertEquals(3, open.get("seats").size());
        assertTrue(open.at("/seats/0/leader").isNull());
        assertTrue(open.at("/seats/0/lat").asDouble() > 20);
        post("/api/office/elections/VS/poll", "{\"open\":false}", ro, null, status().isOk());
        JsonNode closed = getJson("/api/map/VS", null);
        assertFalse(closed.at("/seats/0/leader").isNull());
        assertTrue(closed.get("tally").size() >= 1);
        assertEquals("CLOSED", getJson("/api/elections/VS/forecast", null).get("status").asText());

        JsonNode sumEn = getJson("/api/elections/VS/summary?lang=en", null);
        assertEquals("rules", sumEn.get("source").asText());
        assertThat(sumEn.get("text").asText(), containsString("turnout"));
        assertFalse(sumEn.get("aiAvailable").asBoolean());
        JsonNode sumHi = getJson("/api/elections/VS/summary?lang=hi&ai=true", null);
        assertThat(sumHi.get("text").asText(), containsString("मतदान"));
        JsonNode cs = getJson("/api/elections/VS/constituencies/STE/summary?lang=en", null);
        assertThat(cs.get("text").asText(), allOf(containsString("Devendra Patil declares the most assets"), containsString("4 pending criminal cases"),
            containsString("Harpreet Gill")));
        assertThat(getJson("/api/elections/VS/constituencies/STE/summary?lang=hi", null).get("text").asText(), containsString("उम्मीदवार"));
        mvc.perform(get("/api/elections/VS/constituencies/XXX/summary")).andExpect(status().isNotFound());
    }

    @Test
    void helpChatbotAnswersInEnglishAndHindiWithoutAi() throws Exception {
        JsonNode en = post("/api/chat", "{\"question\":\"Where is my polling booth?\",\"lang\":\"en\"}", null, null, status().isOk());
        assertEquals("en", en.get("lang").asText());
        assertEquals("faq", en.get("source").asText());
        assertEquals("#booth", en.get("link").asText());
        JsonNode hi = post("/api/chat", "{\"question\":\"OTP नहीं आया\",\"lang\":\"en\"}", null, null, status().isOk());
        assertEquals("hi", hi.get("lang").asText());
        assertThat(hi.get("answer").asText(), containsString("OTP"));
        JsonNode hinglish = post("/api/chat", "{\"question\":\"nota kya hai\",\"lang\":\"en\"}", null, null, status().isOk());
        assertEquals("hi", hinglish.get("lang").asText());
        assertThat(hinglish.get("answer").asText(), containsString("नोटा"));
        JsonNode open = post("/api/chat", "{\"question\":\"When does voting close?\",\"lang\":\"en\"}", null, null, status().isOk());
        assertThat(open.get("answer").asText(), containsString("Vidhan Sabha Election 2026: open until"));
        post("/api/chat", "{\"question\":\"  \"}", null, null, status().isBadRequest());
        mvc.perform(get("/api/features")).andExpect(jsonPath("$.ai").value(false));
    }

    @Test
    void scheduleWindowAppliesToBoothVotes() throws Exception {
        String ro = ro();
        Instant now = Instant.now();
        JsonNode kit = post("/api/office/booth-kits", "{\"electionId\":\"LS\",\"acId\":\"RGN\",\"booth\":1}", ro, null, status().isOk());
        String kitId = kit.get("kitId").asText();
        var v = List.of(new BoothSyncService.OfflineBallot(UUID.randomUUID().toString(), "RGN3072265", 1, now.toEpochMilli()));
        post("/api/office/elections/LS/schedule", "{\"start\":\"" + now.minus(5, ChronoUnit.HOURS) + "\",\"end\":\"" + now.minus(1, ChronoUnit.HOURS) + "\"}", ro, null, status().isOk());
        JsonNode r = post("/api/booth-sync", json.writeValueAsString(new BoothSyncService.SyncRequest(kitId, v,
            BoothSyncService.sign(kit.get("secret").asText(), BoothSyncService.canonical(kitId, v)))), null, null, status().isOk());
        assertEquals("REJECTED_OUTSIDE_HOURS", r.at("/outcomes/0/status").asText());
    }
}
