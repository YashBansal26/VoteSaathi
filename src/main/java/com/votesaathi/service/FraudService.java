package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.model.Voter;
import com.votesaathi.model.VoterElection;
import com.votesaathi.repo.VoterElectionRepository;
import com.votesaathi.repo.VoterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Looks for unusual voting patterns that an officer should look into. Each check is a simple, explainable rule
 * (no black box): sudden bursts of votes, many electors voting from one device, votes in the middle of the night,
 * very high turnout, electors who vote minutes after being added to the roll, repeated wrong OTPs or failed face checks,
 * double votes refused at booth sync, one-sided results, and a broken vote ledger. Alerts are leads, not proof.
 */
@Service
public class FraudService {
    private final VoterElectionRepository participation;
    private final VoterRepository voters;
    private final ElectionService elections;
    private final OfficeService office;
    private final LedgerService ledger;
    private final SignalLog signals;
    private final MlClient ml;

    public FraudService(VoterElectionRepository participation, VoterRepository voters, ElectionService elections, OfficeService office,
                        LedgerService ledger, SignalLog signals, MlClient ml) {
        this.participation = participation; this.voters = voters; this.elections = elections; this.office = office;
        this.ledger = ledger; this.signals = signals; this.ml = ml;
    }

    public enum Level { HIGH, MEDIUM, LOW }
    public record Alert(Level level, String kind, String title, String detail, String constituency, Instant at) {}
    /** mlModel: the ML model that also scored the votes, or null when the ML service is off. */
    public record Report(String electionId, Instant checkedAt, boolean includeTest, long votesChecked, int high, int medium, int low, List<Alert> alerts,
                         String mlModel) {}

    private static final Duration BUCKET = Duration.ofMinutes(10);

    @Transactional(readOnly = true)
    public Report check(String electionId, boolean includeTest) {
        Election e = elections.get(electionId);
        List<VoterElection> marks = participation.findByElectionId(e.id()).stream()
            .filter(m -> includeTest || !m.isSimulated()).toList();
        List<Alert> out = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        e.constituencies().forEach(c -> names.put(c.id(), c.number() + " · " + c.name()));

        // 1. bursts: a 10-minute window far busier than usual for that constituency
        Map<String, List<VoterElection>> byCons = marks.stream().collect(Collectors.groupingBy(VoterElection::getConstituencyId));
        for (var en : byCons.entrySet()) {
            Map<Long, Integer> buckets = new TreeMap<>();
            for (VoterElection m : en.getValue()) if (m.getVotedAt() != null) buckets.merge(m.getVotedAt().toEpochMilli() / BUCKET.toMillis(), 1, Integer::sum);
            if (buckets.size() < 3) continue;
            double median = median(buckets.values());
            for (var b : buckets.entrySet()) {
                int n = b.getValue();
                if (n >= 8 && n >= 4 * median) {
                    Instant at = Instant.ofEpochMilli(b.getKey() * BUCKET.toMillis());
                    out.add(new Alert(n >= 8 * median ? Level.HIGH : Level.MEDIUM, "BURST", "Sudden burst of votes",
                        n + " votes in 10 minutes from " + time(at) + ", against a usual " + fmt(median) + " per 10 minutes.", names.get(en.getKey()), at));
                }
            }
        }

        // 2. many different electors voting from one device or network address within 30 minutes
        Map<String, List<VoterElection>> bySource = marks.stream().filter(m -> m.getSourceHash() != null && !m.getSourceHash().startsWith("kit:"))
            .collect(Collectors.groupingBy(VoterElection::getSourceHash));
        for (var en : bySource.entrySet()) {
            List<VoterElection> l = en.getValue().stream().filter(m -> m.getVotedAt() != null).sorted(Comparator.comparing(VoterElection::getVotedAt)).toList();
            int best = 0; Instant bestAt = null;
            for (int i = 0, j = 0; j < l.size(); j++) {
                while (Duration.between(l.get(i).getVotedAt(), l.get(j).getVotedAt()).toMinutes() > 30) i++;
                if (j - i + 1 > best) { best = j - i + 1; bestAt = l.get(i).getVotedAt(); }
            }
            if (best >= 4)
                out.add(new Alert(best >= 10 ? Level.HIGH : Level.MEDIUM, "SAME_DEVICE", "Many electors on one device",
                    best + " different electors voted from the same device or network within 30 minutes. A shared family phone or cyber café can explain a few; more suggests someone voting for others.",
                    null, bestAt));
        }

        // 3. night voting
        for (var en : byCons.entrySet()) {
            long all = en.getValue().size(), night = en.getValue().stream().filter(m -> m.getVotedAt() != null)
                .filter(m -> { int h = m.getVotedAt().atZone(ElectionService.IST).getHour(); return h < 5; }).count();
            if (all >= 10 && night * 4 > all)
                out.add(new Alert(night * 2 > all ? Level.MEDIUM : Level.LOW, "NIGHT", "Many votes at night",
                    night + " of " + all + " votes (" + pct(night, all) + "%) were cast between midnight and 5 AM IST.", names.get(en.getKey()), null));
        }

        // 4. turnout that is unusually high
        OfficeService.Results res = office.results(e.id());
        for (OfficeService.ConstResult c : res.constituencies()) {
            long cast = includeTest ? c.votesCast() : byCons.getOrDefault(c.id(), List.of()).size();
            long el = includeTest ? c.electors() : c.electors() - (c.votesCast() - cast);
            if (el >= 10 && cast * 100 >= el * 95)
                out.add(new Alert(cast >= el ? Level.HIGH : Level.MEDIUM, "TURNOUT", "Unusually high turnout",
                    "Turnout is " + pct(cast, el) + "% (" + cast + " of " + el + " electors). Real turnout above 95% is rare.", c.number() + " · " + c.name(), null));
        }

        // 5. electors who voted within 15 minutes of being added to the roll
        Map<String, Voter> vs = new HashMap<>();
        voters.findAllById(marks.stream().filter(m -> !m.isSimulated()).map(VoterElection::getEpic).toList()).forEach(v -> vs.put(v.getEpic(), v));
        Map<String, Integer> fresh = new HashMap<>();
        for (VoterElection m : marks) {
            Voter v = vs.get(m.getEpic());
            if (v == null || v.getRegisteredAt() == null || m.getVotedAt() == null) continue;
            Duration d = Duration.between(v.getRegisteredAt(), m.getVotedAt());
            if (!d.isNegative() && d.toMinutes() <= 15) fresh.merge(m.getConstituencyId(), 1, Integer::sum);
        }
        fresh.forEach((c, n) -> { if (n >= 3) out.add(new Alert(n >= 10 ? Level.HIGH : Level.MEDIUM, "FRESH_ELECTORS", "Votes straight after joining the roll",
            n + " electors voted within 15 minutes of being added to the roll. Check who added them.", names.get(c), null)); });

        // 6. repeated wrong OTPs, failed face checks and double votes at booths (last 24 hours)
        Instant day = Instant.now().minus(Duration.ofHours(24));
        Map<String, Map<String, Long>> sig = signals.since(day).stream()
            .collect(Collectors.groupingBy(SignalLog.Event::type, Collectors.groupingBy(SignalLog.Event::who, Collectors.counting())));
        long otpAccounts = sig.getOrDefault("OTP_WRONG", Map.of()).values().stream().filter(n -> n >= 5).count();
        if (otpAccounts > 0)
            out.add(new Alert(otpAccounts >= 5 ? Level.HIGH : Level.MEDIUM, "OTP_GUESSING", "Repeated wrong OTPs",
                otpAccounts + " elector account(s) had 5 or more wrong OTPs in the last 24 hours, which can mean someone is trying to sign in as them.", null, null));
        long faceFails = sig.getOrDefault("FACE_FAILED", Map.of()).values().stream().mapToLong(Long::longValue).sum();
        long faceAccounts = sig.getOrDefault("FACE_FAILED", Map.of()).values().stream().filter(n -> n >= 2).count();
        if (faceAccounts > 0)
            out.add(new Alert(Level.MEDIUM, "FACE_FAILED", "Failed face checks",
                faceFails + " face checks did not match in the last 24 hours (" + faceAccounts + " elector(s) failed more than once).", null, null));
        long dup = sig.getOrDefault("BOOTH_DUPLICATE", Map.of()).values().stream().mapToLong(Long::longValue).sum();
        if (dup > 0)
            out.add(new Alert(dup >= 5 ? Level.HIGH : Level.MEDIUM, "DOUBLE_VOTE", "Double votes stopped at booth sync",
                dup + " booth vote(s) were refused in the last 24 hours because the elector had already voted.", null, null));

        // 7. one-sided results (only once counted)
        if (res.election().status() == ElectionService.Status.CLOSED)
            for (OfficeService.ConstResult c : res.constituencies()) {
                if (c.rows() == null || c.votesCast() < 20) continue;
                for (OfficeService.Row r : c.rows())
                    if (!"NOTA".equals(r.partyCode()) && r.votes() * 100 >= c.votesCast() * 85)
                        out.add(new Alert(Level.MEDIUM, "ONE_SIDED", "One-sided result",
                            r.name() + " got " + pct(r.votes(), c.votesCast()) + "% of the votes. Results this lopsided are rare and worth checking.", c.number() + " · " + c.name(), null));
            }

        // 8. the optional ML model (Isolation Forest in ml/): scores every real vote; the rules above stay in place
        String mlModel = mlScore(marks, vs, names, sig, out);

        // 9. the public ledger itself
        LedgerService.Check lc = ledger.verify();
        if (!lc.intact())
            out.add(new Alert(Level.HIGH, "LEDGER", "Vote ledger tampered", lc.reason(), null, null));
        else if (!lc.countsMatch())
            out.add(new Alert(Level.HIGH, "LEDGER", "Ledger and ballots disagree", "The number of ledger blocks does not match the number of stored ballots in some constituencies.", null, null));

        out.sort(Comparator.comparing(Alert::level));
        int h = 0, m = 0, l = 0;
        for (Alert a : out) switch (a.level()) { case HIGH -> h++; case MEDIUM -> m++; default -> l++; }
        return new Report(e.id(), Instant.now(), includeTest, marks.size(), h, m, l, out, mlModel);
    }

    /** Sends the election's real votes to the ML service (hashed voter ids only) and adds one alert per constituency. */
    private String mlScore(List<VoterElection> marks, Map<String, Voter> vs, Map<String, String> names,
                           Map<String, Map<String, Long>> sig, List<Alert> out) {
        if (!ml.configured()) return null;
        List<Map<String, Object>> votes = new ArrayList<>();
        Map<String, String> consOf = new HashMap<>();
        for (VoterElection m : marks) {
            if (m.isSimulated() || m.getVotedAt() == null) continue;
            String who = Hashing.sha256("sig:" + m.getEpic()).substring(0, 10); // same as SignalLog, never the EPIC
            Voter v = vs.get(m.getEpic());
            Map<String, Object> row = new HashMap<>();
            String id = "v" + votes.size();
            row.put("vote_id", id);
            row.put("voter", who);
            row.put("constituency", m.getConstituencyId());
            row.put("voted_at", m.getVotedAt().toString());
            if (m.getSourceHash() != null) row.put("source", m.getSourceHash());
            if (v != null && v.getRegisteredAt() != null) row.put("registered_at", v.getRegisteredAt().toString());
            if (v != null && v.getDob() != null) row.put("age", java.time.Period.between(v.getDob(), java.time.LocalDate.now(ElectionService.IST)).getYears());
            row.put("otp_wrong", sig.getOrDefault("OTP_WRONG", Map.of()).getOrDefault(who, 0L));
            row.put("face_failed", sig.getOrDefault("FACE_FAILED", Map.of()).getOrDefault(who, 0L));
            votes.add(row);
            consOf.put(id, m.getConstituencyId());
        }
        if (votes.isEmpty()) return null;
        com.fasterxml.jackson.databind.JsonNode r = ml.scoreVotes(votes);
        if (r == null) return null;
        int flagged = r.path("flagged").asInt(0);
        Map<String, Integer> perCons = new TreeMap<>();
        Map<String, Map<String, Integer>> reasons = new HashMap<>();
        for (com.fasterxml.jackson.databind.JsonNode x : r.path("results")) {
            if (!x.path("anomaly").asBoolean()) continue;
            String c = consOf.getOrDefault(x.path("vote_id").asText(), "?");
            perCons.merge(c, 1, Integer::sum);
            for (com.fasterxml.jackson.databind.JsonNode reason : x.path("reasons")) reasons.computeIfAbsent(c, k -> new HashMap<>()).merge(reason.asText(), 1, Integer::sum);
        }
        perCons.forEach((c, n) -> {
            List<String> top = reasons.getOrDefault(c, Map.of()).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .limit(3).map(Map.Entry::getKey).toList();
            out.add(new Alert(flagged >= 10 ? Level.HIGH : Level.MEDIUM, "ML_ANOMALY", "Unusual votes found by the ML model",
                n + " vote(s) look unusual to the model" + (top.isEmpty() ? "." : ": " + String.join("; ", top) + "."), names.getOrDefault(c, c), null));
        });
        return r.path("model").asText("ML");
    }

    static double median(Collection<Integer> values) {
        List<Integer> v = new ArrayList<>(values);
        Collections.sort(v);
        int n = v.size();
        return n == 0 ? 0 : n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2.0;
    }

    private static String fmt(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d); }
    private static String pct(long a, long b) { return b == 0 ? "0" : fmt(Math.round(a * 1000.0 / b) / 10.0); }
    private static String time(Instant t) {
        ZonedDateTime z = t.atZone(ElectionService.IST);
        return String.format(Locale.ROOT, "%02d:%02d IST on %d %s", z.getHour(), z.getMinute(), z.getDayOfMonth(),
            z.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH));
    }
}
