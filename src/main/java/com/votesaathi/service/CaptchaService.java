package com.votesaathi.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side image captcha. The answer never leaves the server; each captcha
 * can be checked once and expires after 5 minutes.
 */
@Service
public class CaptchaService {
    private static final String CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final long TTL_S = 300;
    private static final String[] COLORS = {"#3a5bc7", "#c2410c", "#0f766e", "#7c3aed", "#be123c"};

    private record Entry(String answer, Instant expires) {}
    public record Challenge(String id, String svg) {}

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    public Challenge create() {
        if (store.size() > 10_000) store.entrySet().removeIf(e -> e.getValue().expires().isBefore(Instant.now()));
        StringBuilder a = new StringBuilder();
        for (int i = 0; i < 5; i++) a.append(CHARS.charAt(Hashing.RANDOM.nextInt(CHARS.length())));
        String id = UUID.randomUUID().toString();
        store.put(id, new Entry(a.toString(), Instant.now().plusSeconds(TTL_S)));
        return new Challenge(id, svg(a.toString()));
    }

    /** Throws if the captcha is missing, wrong or expired. Single use either way. */
    public void check(String id, String given) {
        Entry e = id == null ? null : store.remove(id);
        if (e == null || e.expires().isBefore(Instant.now()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The captcha has expired. Try the new one.");
        if (given == null || !e.answer().equalsIgnoreCase(given.trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The captcha does not match. Try the new one.");
    }

    /** For automated tests only: reads the answer without using it up. */
    public String peekAnswer(String id) {
        Entry e = store.get(id);
        return e == null ? null : e.answer();
    }

    private static String svg(String text) {
        var r = Hashing.RANDOM;
        StringBuilder s = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 170 56\" role=\"img\" aria-label=\"Captcha image\">");
        s.append("<rect width=\"170\" height=\"56\" rx=\"8\" fill=\"#eef1fb\"/>");
        for (int i = 0; i < 7; i++)
            s.append(String.format("<path d=\"M%d %d Q%d %d %d %d\" stroke=\"%s\" stroke-width=\"1.4\" fill=\"none\" opacity=\".55\"/>",
                r.nextInt(30), r.nextInt(56), 40 + r.nextInt(90), r.nextInt(56), 140 + r.nextInt(30), r.nextInt(56), COLORS[r.nextInt(COLORS.length)]));
        for (int i = 0; i < text.length(); i++) {
            int x = 18 + i * 30 + r.nextInt(6), y = 38 + r.nextInt(8), rot = r.nextInt(50) - 25;
            s.append(String.format("<text x=\"%d\" y=\"%d\" transform=\"rotate(%d %d %d)\" font-family=\"Verdana,sans-serif\" font-size=\"%d\" font-weight=\"700\" fill=\"%s\">%c</text>",
                x, y, rot, x, y, 26 + r.nextInt(6), COLORS[r.nextInt(COLORS.length)], text.charAt(i)));
        }
        for (int i = 0; i < 30; i++)
            s.append(String.format("<circle cx=\"%d\" cy=\"%d\" r=\"1.2\" fill=\"#334\" opacity=\".4\"/>", r.nextInt(170), r.nextInt(56)));
        return s.append("</svg>").toString();
    }
}
