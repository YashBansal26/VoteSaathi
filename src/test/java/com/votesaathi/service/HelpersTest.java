package com.votesaathi.service;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Plain unit tests for the matching, parsing and prediction helpers. */
class HelpersTest {
    @Test
    void namesThatSoundAlikeMatch() {
        assertEquals(100, DuplicateService.nameScore("Gurpreet Kaur", "Kaur Gurpreet"));
        assertEquals(100, DuplicateService.nameScore("Priya Menon", "Priyaa Menon"));
        assertEquals(100, DuplicateService.nameScore("Smt. Sunita Yadav", "Sunita Yadav"));
        assertTrue(DuplicateService.nameScore("Mohammed Imran Khan", "Imran Khan") >= 95);
        assertTrue(DuplicateService.nameScore("Aarav Sharma", "Fatima Shaikh") < 80);
        assertTrue(DuplicateService.swappedDob(LocalDate.of(1990, 4, 12), LocalDate.of(1990, 12, 4)));
        assertFalse(DuplicateService.swappedDob(LocalDate.of(1990, 4, 12), LocalDate.of(1991, 12, 4)));
    }

    @Test
    void csvHandlesQuotesSemicolonsAndLineBreaks() {
        var rows = TableReader.csv("a,b,c\n\"x, y\",\"say \"\"hi\"\"\",\"two\nlines\"\r\n1,,3");
        assertEquals(3, rows.size());
        assertEquals(List.of("x, y", "say \"hi\"", "two\nlines"), rows.get(1));
        assertEquals(List.of("1", "", "3"), rows.get(2));
        assertEquals(List.of("p", "q"), TableReader.csv("p;q\n").get(0));
    }

    @Test
    void datesInCommonIndianFormats() {
        assertEquals(LocalDate.of(1987, 2, 15), ImportService.date("15-02-1987"));
        assertEquals(LocalDate.of(1987, 2, 15), ImportService.date("15/2/1987"));
        assertEquals(LocalDate.of(1987, 2, 15), ImportService.date("1987-02-15"));
        assertNull(ImportService.date("Feb 15"));
        assertEquals("STE", ImportService.assembly("Sitapura East"));
        assertEquals("NVP", ImportService.assembly("12"));
    }

    @Test
    void forecastStaysBetweenVotesSoFarAndElectorate() {
        Instant start = Instant.parse("2026-12-01T00:30:00Z"), end = start.plus(Duration.ofHours(12)), now = start.plus(Duration.ofHours(6));
        List<Instant> votes = new ArrayList<>();
        for (int i = 0; i < 300; i++) votes.add(start.plusSeconds(i * 72L)); // steady 50 per hour for 6 hours
        double[] f = TurnoutForecastService.predict(votes, 1000, start, end, now);
        assertEquals(300, f[0]);
        assertTrue(f[1] > 300 && f[1] <= 1000, "predicted " + f[1]);
        assertTrue(f[2] <= f[1] && f[1] <= f[3]);
        double[] capped = TurnoutForecastService.predict(votes, 310, start, end, now);
        assertEquals(310, capped[1]);
        double[] done = TurnoutForecastService.predict(votes, 1000, start, end, end);
        assertEquals(300, done[1], 0.001);
    }

    @Test
    void personalDetailsAreRemovedBeforeAi() {
        String s = AiService.scrub("My EPIC is NVP1024581, phone +91 9876543210, mail a@b.com, otp 123456");
        assertFalse(s.contains("NVP1024581") || s.contains("9876543210") || s.contains("a@b.com") || s.contains("123456"), s);
    }

    @Test
    void chatLanguageAndTopic() {
        assertEquals("hi", ChatService.language("मेरा बूथ कहाँ है", "en"));
        assertEquals("hi", ChatService.language("vote kaise kare", "en"));
        assertEquals("en", ChatService.language("how do I vote", "en"));
        assertEquals("booth", ChatService.match("where is my polling station").id());
        assertEquals("nota", ChatService.match("what is NOTA").id());
        assertNull(ChatService.match("zzz qqq"));
    }

    @Test
    void boothSignatureIsHmacSha256() {
        // RFC 4231 test case 2 ("Jefe")
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            BoothSyncService.sign("4a656665", "what do ya want for nothing?"));
    }
}
