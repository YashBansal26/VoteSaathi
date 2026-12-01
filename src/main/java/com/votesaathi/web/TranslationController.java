package com.votesaathi.web;

import com.votesaathi.service.OfficerService;
import com.votesaathi.service.OfficerService.Perm;
import com.votesaathi.service.TranslationService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

/** Hindi interface text: a public read for the page, and an officer screen to correct it. */
@RestController
@RequestMapping("/api")
public class TranslationController {
    private static final String OFFICER = "X-Officer-Token";
    private final TranslationService translations;
    private final OfficerService officers;

    public TranslationController(TranslationService translations, OfficerService officers) {
        this.translations = translations; this.officers = officers;
    }

    public record Strings(String lang, Map<String, String> translations) {}

    @GetMapping("/i18n/hi")
    public Strings hindi() { return new Strings(TranslationService.HINDI, translations.hindi()); }

    @GetMapping("/office/translations")
    public TranslationService.Overview overview(@RequestHeader(value = OFFICER, required = false) String t) {
        officers.require(t, Perm.VIEW);
        return translations.overview();
    }

    public record CorrectRequest(String lang, String source, String text) {}

    @PostMapping("/office/translations")
    public void correct(@RequestHeader(value = OFFICER, required = false) String t, @RequestBody CorrectRequest r) {
        translations.correct(r.lang(), r.source(), r.text(), officers.require(t, Perm.TRANSLATE).username());
    }
}
