package com.votesaathi.web;

import com.votesaathi.service.*;
import com.votesaathi.service.OfficerService.Perm;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Vote ledger, live map, turnout forecast, help chatbot, plain-language summaries, face check, offline booth sync,
 * duplicate and fraud screens, and bulk import.
 */
@RestController
@RequestMapping("/api")
public class FeaturesController {
    private static final String OFFICER = "X-Officer-Token", VOTER = "X-Voter-Token";
    private final LedgerService ledger;
    private final MapService map;
    private final TurnoutForecastService forecast;
    private final ChatService chat;
    private final SummaryService summaries;
    private final AiService ai;
    private final VotingService voting;
    private final BoothSyncService booths;
    private final DuplicateService duplicates;
    private final FraudService fraud;
    private final ImportService imports;
    private final OfficerService officers;
    private final FaceService faces;

    public FeaturesController(LedgerService ledger, MapService map, TurnoutForecastService forecast, ChatService chat, SummaryService summaries,
                              AiService ai, VotingService voting, BoothSyncService booths, DuplicateService duplicates, FraudService fraud,
                              ImportService imports, OfficerService officers, FaceService faces) {
        this.ledger = ledger; this.map = map; this.forecast = forecast; this.chat = chat; this.summaries = summaries; this.ai = ai;
        this.voting = voting; this.booths = booths; this.duplicates = duplicates; this.fraud = fraud; this.imports = imports;
        this.officers = officers; this.faces = faces;
    }

    // ---------- public vote ledger ----------
    public record LedgerView(LedgerService.Check check, List<LedgerService.Block> latest) {}

    @GetMapping("/ledger")
    public LedgerView ledger() { return new LedgerView(ledger.verify(), ledger.latest()); }

    @GetMapping("/ledger/blocks")
    public List<LedgerService.Block> blocks(@RequestParam(defaultValue = "0") long after, @RequestParam(defaultValue = "1000") int size) {
        return ledger.page(after, size);
    }

    @GetMapping("/ledger/receipt/{code}")
    public LedgerService.Block ledgerReceipt(@PathVariable String code) { return ledger.find(code); }

    // ---------- live map, forecast, summaries, chatbot ----------
    @GetMapping("/map/{electionId}")
    public MapService.MapData map(@PathVariable String electionId) { return map.map(electionId); }

    @GetMapping("/elections/{id}/forecast")
    public TurnoutForecastService.Forecast forecast(@PathVariable String id) { return forecast.forecast(id); }

    @GetMapping("/elections/{id}/summary")
    public SummaryService.Summary resultsSummary(@PathVariable String id, @RequestParam(defaultValue = "en") String lang,
                                                 @RequestParam(defaultValue = "false") boolean ai) {
        return summaries.results(id, lang, ai);
    }

    @GetMapping("/elections/{id}/constituencies/{cid}/summary")
    public SummaryService.Summary candidateSummary(@PathVariable String id, @PathVariable String cid, @RequestParam(defaultValue = "en") String lang,
                                                   @RequestParam(defaultValue = "false") boolean ai) {
        return summaries.candidates(id, cid, lang, ai);
    }

    public record ChatRequest(String question, String lang) {}

    @PostMapping("/chat")
    public ChatService.Reply chat(@RequestBody ChatRequest r, HttpServletRequest req) {
        return chat.ask(r.question(), r.lang(), req.getRemoteAddr());
    }

    @GetMapping("/features")
    public Map<String, Object> features() {
        return Map.of("ai", ai.enabled(), "faceRequired", faces.required(), "faceThreshold", faces.threshold());
    }

    // ---------- face check at sign-in ----------
    public record FaceRequest(double[] descriptor) {}
    public record SkipRequest(String reason) {}

    @PostMapping("/voter/face")
    public VotingService.FaceResult face(@RequestHeader(value = VOTER, required = false) String t, @RequestBody FaceRequest r) {
        return voting.verifyFace(t, r.descriptor());
    }

    @PostMapping("/voter/face/skip")
    public VotingService.VoterSessionView skipFace(@RequestHeader(value = VOTER, required = false) String t, @RequestBody(required = false) SkipRequest r) {
        return voting.skipFace(t, r == null ? null : r.reason());
    }

    // ---------- offline booth mode ----------
    public record KitRequest(String electionId, String acId, int booth) {}

    @PostMapping("/office/booth-kits")
    public BoothSyncService.Kit issueKit(@RequestHeader(value = OFFICER, required = false) String t, @RequestBody KitRequest r) {
        return booths.issue(r.electionId(), r.acId(), r.booth(), officers.require(t, Perm.BOOTH).username());
    }

    @GetMapping("/office/booth-kits")
    public List<BoothSyncService.KitView> kits(@RequestHeader(value = OFFICER, required = false) String t, @RequestParam(defaultValue = "VS") String election) {
        officers.require(t, Perm.VIEW);
        return booths.list(election);
    }

    @PostMapping("/office/booth-kits/{id}/revoke")
    public void revokeKit(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String id) {
        booths.revoke(id, officers.require(t, Perm.POLL).username());
    }

    /** Called by a booth device. Authenticated by the kit's HMAC signature, not by an officer session (which may have expired offline). */
    @PostMapping("/booth-sync")
    public BoothSyncService.SyncResult boothSync(@RequestBody BoothSyncService.SyncRequest r) { return booths.sync(r); }

    // ---------- duplicates, fraud, import ----------
    @GetMapping("/office/duplicates")
    public DuplicateService.Scan duplicates(@RequestHeader(value = OFFICER, required = false) String t) {
        officers.require(t, Perm.VIEW);
        return duplicates.scan();
    }

    @GetMapping("/office/fraud")
    public FraudService.Report fraud(@RequestHeader(value = OFFICER, required = false) String t, @RequestParam(defaultValue = "VS") String election,
                                     @RequestParam(defaultValue = "false") boolean includeTest) {
        officers.require(t, Perm.VIEW);
        return fraud.check(election, includeTest);
    }

    private static ImportService.Kind kind(String k) {
        return switch (k == null ? "" : k.toLowerCase()) {
            case "voters" -> ImportService.Kind.VOTERS;
            case "candidates" -> ImportService.Kind.CANDIDATES;
            default -> throw new ApiException(HttpStatus.NOT_FOUND, "Import voters or candidates.");
        };
    }

    @PostMapping(value = "/office/import/{kind}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportService.Report importFile(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String kind,
                                           @RequestParam("file") MultipartFile file, @RequestParam(defaultValue = "false") boolean commit) throws IOException {
        String by = officers.require(t, Perm.IMPORT).username();
        return imports.importFile(kind(kind), file.getOriginalFilename(), file.getBytes(), commit, by);
    }

    @GetMapping(value = "/office/import/{kind}/template", produces = "text/csv")
    public ResponseEntity<String> template(@PathVariable String kind) {
        ImportService.Kind k = kind(kind);
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=votesaathi-" + k.name().toLowerCase() + "-template.csv")
            .body(ImportService.template(k));
    }
}
