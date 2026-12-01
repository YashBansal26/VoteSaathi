package com.votesaathi.web;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.Receipt;
import com.votesaathi.repo.ReceiptRepository;
import com.votesaathi.repo.VoterElectionRepository;
import com.votesaathi.repo.VoterRepository;
import com.votesaathi.service.*;
import com.votesaathi.service.OfficerService.Perm;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private static final String OFFICER = "X-Officer-Token", VOTER = "X-Voter-Token";
    private final VotingService voting;
    private final RegistrationService registration;
    private final OfficeService office;
    private final OfficerService officers;
    private final AuditService audit;
    private final ElectionService elections;
    private final VoterInfoService voterInfo;
    private final ReceiptRepository receipts;
    private final VoterRepository voters;
    private final VoterElectionRepository participation;
    private final CaptchaService captcha;
    private final SourceHasher sources;

    public ApiController(VotingService voting, RegistrationService registration, OfficeService office, OfficerService officers,
                         AuditService audit, ElectionService elections, VoterInfoService voterInfo, ReceiptRepository receipts,
                         VoterRepository voters, VoterElectionRepository participation, CaptchaService captcha,
                         SourceHasher sources) {
        this.sources = sources;
        this.voting = voting; this.registration = registration; this.office = office; this.officers = officers;
        this.audit = audit; this.elections = elections; this.voterInfo = voterInfo; this.receipts = receipts;
        this.voters = voters; this.participation = participation; this.captcha = captcha;
    }

    // ---------- public ----------
    @GetMapping("/captcha")
    public CaptchaService.Challenge captcha() { return captcha.create(); }

    public record ElectionStat(ElectionService.ElectionView election, long votesCast) {}
    public record Stats(long electors, long receipts, List<ElectionStat> elections) {}

    @GetMapping("/stats")
    public Stats stats() {
        List<ElectionStat> list = elections.views().stream()
            .map(v -> new ElectionStat(v, participation.countByElectionId(v.id()))).toList();
        return new Stats(voters.count(), receipts.count(), list);
    }

    @GetMapping("/elections")
    public List<ElectionService.ElectionView> electionList() { return elections.views(); }

    public record ElectionDetail(ElectionService.ElectionView election, List<ElectionData.Constituency> constituencies) {}

    /** Election with all constituencies and candidate profiles (affidavit data). */
    @GetMapping("/elections/{id}")
    public ElectionDetail election(@PathVariable String id) {
        ElectionData.Election e = elections.get(id);
        return new ElectionDetail(elections.view(e), e.constituencies());
    }

    @GetMapping("/elections/{id}/results")
    public OfficeService.Results results(@PathVariable String id) { return office.results(id); }

    public record SampleVoter(String epic, LocalDate dob, String constituencyId) {}

    @GetMapping("/demo/voters")
    public List<SampleVoter> sampleVoters() {
        return voters.findBySimulatedFalseOrderByEpic().stream().limit(12)
            .map(v -> new SampleVoter(v.getEpic(), v.getDob(), v.getConstituencyId())).toList();
    }

    // ---------- booth finder and voter slip ----------
    public record BoothRequest(String epic, String captchaId, String captcha) {}
    public record SlipRequest(String epic, LocalDate dob) {}

    @PostMapping("/booth")
    public VoterInfoService.BoothInfo booth(@RequestBody BoothRequest r) {
        captcha.check(r.captchaId(), r.captcha());
        return voterInfo.lookup(r.epic());
    }

    @PostMapping(value = "/voter-slip", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> slip(@RequestBody SlipRequest r) {
        byte[] pdf = voterInfo.slipPdf(r.epic(), r.dob());
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", "attachment; filename=voter-slip-" + r.epic().trim().toUpperCase() + ".pdf").body(pdf);
    }

    // ---------- voting ----------
    public record OtpRequest(String epic, LocalDate dob, String captchaId, String captcha) {}
    public record OtpVerify(String sessionId, String otp) {}
    public record CastRequest(String voterToken, String electionId, int candidateIndex) {}

    @PostMapping("/auth/otp")
    public VotingService.OtpResponse requestOtp(@RequestBody OtpRequest r) {
        captcha.check(r.captchaId(), r.captcha());
        return voting.requestOtp(r.epic(), r.dob());
    }

    @PostMapping("/auth/verify")
    public VotingService.VoterSessionView verify(@RequestBody OtpVerify r) { return voting.verifyOtp(r.sessionId(), r.otp()); }

    @GetMapping("/voter/session")
    public VotingService.VoterSessionView voterSession(@RequestHeader(value = VOTER, required = false) String t) { return voting.session(t); }

    @PostMapping("/voter/logout")
    public void voterLogout(@RequestHeader(value = VOTER, required = false) String t) { voting.endSession(t); }

    @PostMapping("/vote")
    public VotingService.CastResult vote(@RequestBody CastRequest r, jakarta.servlet.http.HttpServletRequest req) {
        return voting.cast(r.voterToken(), r.electionId(), r.candidateIndex(), sources.hash(req));
    }

    // ---------- receipts and audit ----------
    public record ReceiptView(String code, String election, String constituency, Instant castAt) {}
    public record Bulletin(long total, Map<String, Long> perElection, List<ReceiptView> latest) {}

    @GetMapping("/receipts/{code}")
    public ReceiptView receipt(@PathVariable String code) {
        return receipts.findById(code.trim().toUpperCase()).map(ApiController::view)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That code is not on the bulletin board."));
    }

    @GetMapping("/bulletin")
    public Bulletin bulletin() {
        Map<String, Long> per = new LinkedHashMap<>();
        ElectionData.ELECTIONS.forEach(e -> per.put(e.name(), receipts.countByElectionId(e.id())));
        return new Bulletin(receipts.count(), per, receipts.findTop12ByOrderByCastAtDesc().stream().map(ApiController::view).toList());
    }

    @GetMapping("/audit/verify")
    public AuditService.ChainCheck verifyChain() { return audit.verify(); }

    private static ReceiptView view(Receipt r) {
        var e = ElectionData.findElection(r.getElectionId() == null ? "VS" : r.getElectionId()).orElse(null);
        String cons = e == null ? r.getConstituencyId()
            : ElectionData.findConstituency(e, r.getConstituencyId()).map(c -> c.name()).orElse(r.getConstituencyId());
        return new ReceiptView(r.getCode(), e == null ? "" : e.name(), cons, r.getCastAt());
    }

    // ---------- registration ----------
    public record RegistrationRequest(String name, LocalDate dob, String gender, String mobile, String email, String constituencyId,
                                      String address, boolean declaration, String captchaId, String captcha, String photo, double[] faceDescriptor) {}

    @PostMapping("/registrations")
    public Map<String, String> register(@RequestBody RegistrationRequest r) {
        captcha.check(r.captchaId(), r.captcha());
        return Map.of("ref", registration.submit(new RegistrationService.NewRegistration(
            r.name(), r.dob(), r.gender(), r.mobile(), r.constituencyId(), r.address(), r.email(), r.declaration(), r.photo(), r.faceDescriptor())));
    }

    @GetMapping("/registrations/{ref}")
    public RegistrationService.StatusView registrationStatus(@PathVariable String ref) { return registration.status(ref); }

    // ---------- election office (token in X-Officer-Token) ----------
    public record LoginRequest(String username, String password, String captchaId, String captcha) {}
    public record Me(String token, String username, String displayName, String role, Set<Perm> permissions) {}
    public record PollRequest(boolean open) {}
    public record ScheduleRequest(Instant start, Instant end) {}
    public record PasswordRequest(String current, String next) {}

    private static Me me(OfficerService.Session s) { return new Me(s.token(), s.username(), s.displayName(), s.role().name(), s.permissions()); }

    @PostMapping("/office/login")
    public Me login(@RequestBody LoginRequest r) {
        captcha.check(r.captchaId(), r.captcha());
        return me(officers.login(r.username(), r.password()));
    }

    @GetMapping("/office/me")
    public Me whoami(@RequestHeader(value = OFFICER, required = false) String t) { return me(officers.require(t, Perm.VIEW)); }

    @PostMapping("/office/logout")
    public void logout(@RequestHeader(value = OFFICER, required = false) String t) { officers.logout(t); }

    @PostMapping("/office/password")
    public void password(@RequestHeader(value = OFFICER, required = false) String t, @RequestBody PasswordRequest r) {
        officers.changePassword(officers.require(t, Perm.VIEW), r.current(), r.next());
    }

    @GetMapping("/office/dashboard")
    public OfficeService.Dashboard dashboard(@RequestHeader(value = OFFICER, required = false) String t,
                                             @RequestParam(defaultValue = "VS") String election) {
        officers.require(t, Perm.VIEW);
        return office.dashboard(election);
    }

    @PostMapping("/office/elections/{id}/poll")
    public void setPoll(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String id, @RequestBody PollRequest r) {
        office.setPoll(id, r.open(), officers.require(t, Perm.POLL).username());
    }

    @PostMapping("/office/elections/{id}/schedule")
    public void schedule(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String id, @RequestBody ScheduleRequest r) {
        office.setSchedule(id, r.start(), r.end(), officers.require(t, Perm.SCHEDULE).username());
    }

    @PostMapping("/office/elections/{id}/simulate")
    public void simulate(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String id) {
        office.simulate(id, 60, officers.require(t, Perm.SIMULATE).username());
    }

    @GetMapping(value = "/office/elections/{id}/results.csv", produces = "text/csv")
    public ResponseEntity<String> resultsCsv(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String id) {
        officers.require(t, Perm.EXPORT);
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=votesaathi-" + id + "-results.csv").body(office.resultsCsv(id));
    }

    @PostMapping("/office/registrations/{ref}/approve")
    public Map<String, String> approve(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String ref) {
        return Map.of("epic", registration.approve(ref, officers.require(t, Perm.REGISTRATIONS).username()));
    }

    @PostMapping("/office/registrations/{ref}/reject")
    public void reject(@RequestHeader(value = OFFICER, required = false) String t, @PathVariable String ref) {
        registration.reject(ref, officers.require(t, Perm.REGISTRATIONS).username());
    }
}
