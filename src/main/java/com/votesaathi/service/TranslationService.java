package com.votesaathi.service;

import com.votesaathi.model.Translation;
import com.votesaathi.model.Translation.Origin;
import com.votesaathi.model.Translation.Status;
import com.votesaathi.repo.TranslationRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.InputStream;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Hindi interface text. The built-in dictionary (static/i18n/hi.json) is loaded into the translation table on
 * every start; officers can correct any entry from the Election office, and their corrections are never overwritten.
 * Works fully offline: no translation service is used.
 */
@Service
public class TranslationService {
    private static final Logger log = LoggerFactory.getLogger(TranslationService.class);
    public static final String SEED_FILE = "static/i18n/hi.json";
    public static final String HINDI = "hi";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private final TranslationRepository repo;
    private final AuditService audit;
    private final Map<String, String> builtIn;

    public TranslationService(TranslationRepository repo, AuditService audit, ObjectMapper json) {
        this.repo = repo; this.audit = audit;
        try (InputStream in = new ClassPathResource(SEED_FILE).getInputStream()) {
            this.builtIn = Collections.unmodifiableMap(json.readValue(in, new TypeReference<LinkedHashMap<String, String>>() {}));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read " + SEED_FILE, e);
        }
    }

    private static void checkLang(String lang) {
        if (!HINDI.equals(lang == null ? "" : lang.trim().toLowerCase()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "This language is not supported.");
    }

    /** Loads the built-in dictionary. Adds new strings and refreshes unedited ones; never touches officer corrections. */
    @Transactional
    public void seed() {
        Map<String, Translation> have = new HashMap<>();
        repo.findByLang(HINDI).forEach(t -> have.put(t.getSourceText(), t));
        int added = 0, updated = 0;
        for (var e : builtIn.entrySet()) {
            Translation t = have.get(e.getKey());
            if (t == null) { repo.save(new Translation(HINDI, e.getKey(), e.getValue(), Origin.SEED, Status.OK, "built-in")); added++; }
            else if (t.getOrigin() != Origin.OFFICER && !t.getText().equals(e.getValue())) { t.set(e.getValue(), Origin.SEED, Status.OK, "built-in"); updated++; }
        }
        if (added + updated > 0) log.info("Hindi dictionary: {} strings added, {} refreshed", added, updated);
    }

    /** Hindi text for the page: the stored table (with officers' corrections), falling back to the built-in dictionary. */
    @Transactional(readOnly = true)
    public Map<String, String> hindi() {
        Map<String, String> out = new HashMap<>();
        for (Translation t : repo.findByLangAndStatus(HINDI, Status.OK))
            if (builtIn.containsKey(t.getSourceText())) out.put(t.getSourceText(), t.getText());
        builtIn.forEach(out::putIfAbsent);
        return out;
    }

    // ---------- officer screen ----------
    public record Row(String source, String text, String builtIn, String origin, String updatedBy, Instant updatedAt) {}
    public record Overview(String lang, int total, int corrected, List<Row> rows) {}

    @Transactional(readOnly = true)
    public Overview overview() {
        Map<String, Translation> have = new HashMap<>();
        repo.findByLang(HINDI).forEach(t -> have.put(t.getSourceText(), t));
        List<Row> rows = new ArrayList<>();
        int corrected = 0;
        for (var e : builtIn.entrySet()) {
            Translation t = have.get(e.getKey());
            if (t != null && t.getOrigin() == Origin.OFFICER) corrected++;
            rows.add(t == null ? new Row(e.getKey(), e.getValue(), e.getValue(), Origin.SEED.name(), null, null)
                : new Row(e.getKey(), t.getText(), e.getValue(), t.getOrigin().name(), t.getUpdatedBy(), t.getUpdatedAt()));
        }
        return new Overview(HINDI, rows.size(), corrected, rows);
    }

    /** An officer corrects a Hindi string. An empty text restores the built-in wording. */
    @Transactional
    public void correct(String lang, String source, String text, String officer) {
        checkLang(lang);
        if (source == null || !builtIn.containsKey(source)) throw new ApiException(HttpStatus.BAD_REQUEST, "This text is not part of the site.");
        String v = text == null ? "" : text.trim();
        Translation t = repo.findByLangAndSourceText(HINDI, source).orElse(null);
        if (v.isEmpty()) {
            String original = builtIn.get(source);
            if (t == null) repo.save(new Translation(HINDI, source, original, Origin.SEED, Status.OK, "built-in"));
            else t.set(original, Origin.SEED, Status.OK, "built-in");
            audit.append("TRANSLATION", officer + " restored the built-in Hindi text of \"" + clip(source) + "\"");
            return;
        }
        if (v.length() > 3000) throw new ApiException(HttpStatus.BAD_REQUEST, "This translation is too long.");
        Set<String> need = new HashSet<>(), got = new HashSet<>();
        PLACEHOLDER.matcher(source).results().forEach(r -> need.add(r.group()));
        PLACEHOLDER.matcher(v).results().forEach(r -> got.add(r.group()));
        if (!got.containsAll(need)) throw new ApiException(HttpStatus.BAD_REQUEST, "Keep every placeholder such as {n} from the English text.");
        if (t == null) repo.save(new Translation(HINDI, source, v, Origin.OFFICER, Status.OK, officer));
        else t.set(v, Origin.OFFICER, Status.OK, officer);
        audit.append("TRANSLATION", officer + " corrected the Hindi text of \"" + clip(source) + "\"");
    }

    private static String clip(String s) { return s.length() > 60 ? s.substring(0, 60) + "…" : s; }
}
