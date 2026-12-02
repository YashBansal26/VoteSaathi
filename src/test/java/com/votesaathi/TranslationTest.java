package com.votesaathi;

import com.votesaathi.repo.TranslationRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Hindi works offline from the built-in dictionary, and officers can correct it. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class TranslationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CaptchaService captchaService;
    @Autowired TranslationRepository repo;

    private JsonNode send(String url, String body, String officer, ResultMatcher expect) throws Exception {
        var req = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (officer != null) req.header("X-Officer-Token", officer);
        String s = mvc.perform(req).andExpect(expect).andReturn().getResponse().getContentAsString();
        return s.isEmpty() ? null : json.readTree(s);
    }

    private String officer(String user, String pass) throws Exception {
        String id = json.readTree(mvc.perform(get("/api/captcha")).andReturn().getResponse().getContentAsString()).get("id").asText();
        return send("/api/office/login", "{\"username\":\"" + user + "\",\"password\":\"" + pass + "\",\"captchaId\":\"" + id
            + "\",\"captcha\":\"" + captchaService.peekAnswer(id).toLowerCase() + "\"}", null, status().isOk()).get("token").asText();
    }

    @Test
    void hindiDictionaryIsSeeded() throws Exception {
        mvc.perform(get("/api/i18n/hi")).andExpect(status().isOk())
            .andExpect(jsonPath("$.translations.Vote").value("वोट"))
            .andExpect(jsonPath("$.translations['Why choose VoteSaathi?']").value("वोटसाथी क्यों चुनें?"));
        mvc.perform(get("/api/i18n/ta")).andExpect(status().isNotFound());
    }

    @Test
    void accessibilityControlsHaveHindi() throws Exception {
        // The voice reader speaks these in Hindi, so a missing entry would be read out in English.
        mvc.perform(get("/api/i18n/hi")).andExpect(status().isOk())
            .andExpect(jsonPath("$.translations['High contrast']").value("हाई कॉन्ट्रास्ट"))
            .andExpect(jsonPath("$.translations['Read this page aloud']").value("यह पेज पढ़कर सुनाएँ"))
            .andExpect(jsonPath("$.translations['Voice: {l}']").value("आवाज़: {l}"))
            .andExpect(jsonPath("$.translations['Speed: {s}']").value("गति: {s}"))
            .andExpect(jsonPath("$.translations['Number {i}. {n}, {p}, symbol {s}.']").exists())
            .andExpect(jsonPath("$.translations['Audio ballot. {e}. {c}.']").exists());
    }

    @Test
    void officersCanCorrectAndRestoreHindi() throws Exception {
        String ro = officer("returning", "ro-test-pass"), obs = officer("observer", "ob-test-pass");
        mvc.perform(get("/api/office/translations").header("X-Officer-Token", obs)).andExpect(status().isOk())
            .andExpect(jsonPath("$.corrected").value(0));
        String fix = "{\"lang\":\"hi\",\"source\":\"{n} votes cast\",\"text\":\"कुल {n} वोट पड़े\"}";
        send("/api/office/translations", fix, obs, status().isForbidden());
        send("/api/office/translations", "{\"lang\":\"hi\",\"source\":\"{n} votes cast\",\"text\":\"वोट पड़े\"}", ro, status().isBadRequest());
        send("/api/office/translations", "{\"lang\":\"hi\",\"source\":\"not on the site\",\"text\":\"x\"}", ro, status().isBadRequest());
        send("/api/office/translations", fix, ro, status().isOk());
        mvc.perform(get("/api/i18n/hi")).andExpect(jsonPath("$.translations['{n} votes cast']").value("कुल {n} वोट पड़े"));
        assert repo.findByLangAndSourceText("hi", "{n} votes cast").get().getOrigin().name().equals("OFFICER");

        send("/api/office/translations", "{\"lang\":\"hi\",\"source\":\"{n} votes cast\",\"text\":\"\"}", ro, status().isOk());
        mvc.perform(get("/api/i18n/hi")).andExpect(jsonPath("$.translations['{n} votes cast']").value("{n} वोट डाले गए"));
    }
}
