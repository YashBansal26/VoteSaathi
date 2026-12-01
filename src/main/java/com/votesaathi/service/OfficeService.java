package com.votesaathi.service;

import com.votesaathi.model.*;
import com.votesaathi.model.ElectionData.Candidate;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Election office: poll control, schedules, turnout (including hourly), results and test votes. */
@Service
public class OfficeService {
    private final VoterRepository voters;
    private final VoterElectionRepository participation;
    private final BallotRepository ballots;
    private final ReceiptRepository receipts;
    private final RegistrationRepository regs;
    private final AuditService audit;
    private final ElectionService elections;
    private final LedgerService ledger;

    public OfficeService(VoterRepository voters, VoterElectionRepository participation, BallotRepository ballots,
                         ReceiptRepository receipts, RegistrationRepository regs, AuditService audit, ElectionService elections,
                         LedgerService ledger) {
        this.voters = voters; this.participation = participation; this.ballots = ballots; this.receipts = receipts;
        this.regs = regs; this.audit = audit; this.elections = elections; this.ledger = ledger;
    }

    public record Row(int serial, String name, String partyCode, String party, String symbol, long votes) {}
    public record ConstResult(String id, int number, String name, String kind, long electors, long votesCast, int candidates,
                              List<Row> rows, String outcome) {}
    public record Results(ElectionService.ElectionView election, long electors, long votesCast, List<ConstResult> constituencies) {}
    public record HourPoint(String hour, long votes, double cumulativePct) {}
    public record Series(String constituencyId, String name, long electors, List<HourPoint> points) {}
    public record HourlyTurnout(List<String> hours, Series overall, List<Series> constituencies) {}
    public record Dashboard(Results results, HourlyTurnout hourly, List<ElectionService.ElectionView> elections,
                            long pending, List<Registration> pendingApplications, List<AuditEntry> audit) {}

    private long electors(Constituency c) { return voters.countByConstituencyIdIn(c.covers()); }

    /** Turnout always; candidate counts only once the election is closed. */
    @Transactional(readOnly = true)
    public Results results(String electionId) {
        Election e = elections.get(electionId);
        ElectionService.ElectionView ev = elections.view(e);
        boolean counted = ev.status() == ElectionService.Status.CLOSED;
        Map<String, long[]> tally = new HashMap<>();
        if (counted) {
            for (Object[] r : ballots.tally(e.id())) {
                Constituency c = ElectionData.findConstituency(e, (String) r[0]).orElse(null);
                if (c == null) continue;
                tally.computeIfAbsent(c.id(), k -> new long[c.candidates().size()])[(Integer) r[1]] = (Long) r[2];
            }
        }
        List<ConstResult> list = new ArrayList<>();
        long allEl = 0, allCast = 0;
        for (Constituency c : e.constituencies()) {
            long el = electors(c), cast = participation.countByElectionIdAndConstituencyId(e.id(), c.id());
            allEl += el; allCast += cast;
            List<Row> rows = null;
            String outcome = null;
            if (counted) {
                long[] t = tally.getOrDefault(c.id(), new long[c.candidates().size()]);
                rows = new ArrayList<>();
                for (Candidate k : c.candidates())
                    rows.add(new Row(k.index() + 1, k.name(), k.party().code(), k.party().name(), k.party().symbol(), t[k.index()]));
                outcome = outcome(c, t);
            }
            list.add(new ConstResult(c.id(), c.number(), c.name(), c.kind(), el, cast, c.candidates().size(), rows, outcome));
        }
        return new Results(ev, allEl, allCast, list);
    }

    /** Votes per hour (IST) and cumulative turnout over the last 12 hours of polling. Never reveals choices. */
    @Transactional(readOnly = true)
    public HourlyTurnout hourly(String electionId) {
        Election e = elections.get(electionId);
        ElectionService.Schedule sc = elections.schedule(e);
        Instant endRef = Instant.now().isAfter(sc.end()) ? sc.end() : Instant.now();
        ZonedDateTime lastHour = endRef.atZone(ElectionService.IST).truncatedTo(ChronoUnit.HOURS);
        int n = 12;
        ZonedDateTime first = lastHour.minusHours(n - 1);
        List<String> hours = new ArrayList<>();
        DateTimeFormatter f = DateTimeFormatter.ofPattern("HH:mm");
        for (int i = 0; i < n; i++) hours.add(first.plusHours(i).format(f));

        Map<String, long[]> perHour = new HashMap<>();
        Map<String, Long> before = new HashMap<>();
        for (Object[] r : participation.votesSince(e.id(), Instant.EPOCH)) {
            String cid = (String) r[0];
            Instant t = (Instant) r[1];
            ZonedDateTime z = t.atZone(ElectionService.IST);
            if (z.isBefore(first)) { before.merge(cid, 1L, Long::sum); continue; }
            int idx = (int) ChronoUnit.HOURS.between(first, z.truncatedTo(ChronoUnit.HOURS));
            if (idx >= 0 && idx < n) perHour.computeIfAbsent(cid, k -> new long[n])[idx]++;
        }
        List<Series> series = new ArrayList<>();
        long[] allVotes = new long[n];
        long allEl = 0, allBefore = 0;
        for (Constituency c : e.constituencies()) {
            long el = electors(c), cum = before.getOrDefault(c.id(), 0L);
            allEl += el; allBefore += cum;
            long[] h = perHour.getOrDefault(c.id(), new long[n]);
            List<HourPoint> pts = new ArrayList<>();
            for (int i = 0; i < n; i++) { cum += h[i]; allVotes[i] += h[i]; pts.add(new HourPoint(hours.get(i), h[i], pct(cum, el))); }
            series.add(new Series(c.id(), c.name(), el, pts));
        }
        List<HourPoint> all = new ArrayList<>();
        long cum = allBefore;
        for (int i = 0; i < n; i++) { cum += allVotes[i]; all.add(new HourPoint(hours.get(i), allVotes[i], pct(cum, allEl))); }
        return new HourlyTurnout(hours, new Series("ALL", "All constituencies", allEl, all), series);
    }

    private static double pct(long a, long b) { return b == 0 ? 0 : Math.round(a * 1000.0 / b) / 10.0; }

    @Transactional(readOnly = true)
    public Dashboard dashboard(String electionId) {
        List<Registration> pending = regs.findByStatusOrderBySubmittedAt(Registration.Status.PENDING);
        return new Dashboard(results(electionId), hourly(electionId), elections.views(), pending.size(), pending, audit.latest());
    }

    /** Winner is the top candidate by votes; NOTA cannot win (as in Indian elections). */
    static String outcome(Constituency c, long[] t) {
        List<Candidate> real = c.candidates().stream().filter(k -> !k.isNota())
            .sorted((a, b) -> Long.compare(t[b.index()], t[a.index()])).toList();
        long total = Arrays.stream(t).sum();
        if (total == 0) return "No votes cast.";
        Candidate w = real.get(0);
        long margin = t[w.index()] - (real.size() > 1 ? t[real.get(1).index()] : 0);
        if (margin == 0) return "Tie between the leading candidates.";
        return w.name() + " (" + w.party().name() + ") wins by " + margin + " votes.";
    }

    public String resultsCsv(String electionId) {
        Results r = results(electionId);
        if (r.election().status() != ElectionService.Status.CLOSED)
            throw new ApiException(HttpStatus.CONFLICT, "Results are published after the poll closes.");
        StringBuilder sb = new StringBuilder("election,constituency_no,constituency,serial,candidate,party,votes,electors,votes_cast\n");
        for (ConstResult c : r.constituencies())
            for (Row x : c.rows())
                sb.append(csv(r.election().name())).append(',').append(c.number()).append(',').append(csv(c.name())).append(',')
                  .append(x.serial()).append(',').append(csv(x.name())).append(',').append(csv(x.party())).append(',')
                  .append(x.votes()).append(',').append(c.electors()).append(',').append(c.votesCast()).append('\n');
        return sb.toString();
    }

    private static String csv(String v) { return "\"" + v.replace("\"", "\"\"") + "\""; }

    @Transactional
    public void setPoll(String electionId, boolean open, String by) {
        Election e = elections.get(electionId);
        elections.setClosedByOfficer(e, !open);
        audit.append(open ? "POLL_OPEN" : "POLL_CLOSE", e.name() + (open ? ": poll reopened" : ": poll closed with "
            + participation.countByElectionId(e.id()) + " votes cast; vote ledger head " + ledger.head().substring(0, 16)) + " by " + by);
    }

    @Transactional
    public void setSchedule(String electionId, Instant start, Instant end, String by) {
        Election e = elections.get(electionId);
        elections.setSchedule(e, start, end);
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm").withZone(ElectionService.IST);
        audit.append("SCHEDULE", e.name() + ": polling set to " + f.format(start) + " to " + f.format(end) + " IST by " + by);
    }

    @Transactional
    public void simulate(String electionId, int n, String by) {
        Election e = elections.get(electionId);
        if (!elections.isOpen(e)) throw new ApiException(HttpStatus.CONFLICT, "Open the poll first.");
        Random r = Hashing.RANDOM;
        ElectionService.Schedule sc = elections.schedule(e);
        Instant now = Instant.now(), from = now.minus(Duration.ofHours(10));
        if (from.isBefore(sc.start())) from = sc.start();
        long span = Math.max(1, Duration.between(from, now).toSeconds());
        List<String> acs = new ArrayList<>(ElectionData.ASSEMBLY.keySet());
        Collections.sort(acs);
        for (int k = 0; k < n; k++) {
            String ac = acs.get(k % acs.size());
            Constituency c = ElectionData.forVoter(e, ac);
            double[] w = new double[c.candidates().size()];
            double sum = 0;
            for (int i = 0; i < w.length; i++) { w[i] = c.candidates().get(i).isNota() ? 0.4 : 1 + ((i * 7 + c.number()) % 5); sum += w[i]; }
            double x = r.nextDouble() * sum; int pick = 0;
            for (double acc = 0; pick < w.length - 1; pick++) { acc += w[pick]; if (x < acc) break; }
            String epic;
            do { epic = ac + (9_000_000 + r.nextInt(1_000_000)); } while (voters.existsById(epic));
            Voter v = new Voter(epic, "Simulated voter", LocalDate.of(1990, 1, 1), "0000000000", ac, k % 2);
            v.setSimulated(true);
            v.setSource("SIMULATION");
            voters.save(v);
            // a busier morning and evening, like a real polling day
            double u = r.nextDouble();
            Instant at = from.plusSeconds((long) (span * (u < 0.5 ? Math.sqrt(u / 2) : 1 - Math.sqrt((1 - u) / 2))));
            participation.save(new VoterElection(epic, e.id(), c.id(), at, true).via("TEST", null));
            ballots.save(new Ballot(e.id(), c.id(), pick));
            String code = Hashing.receiptCode();
            receipts.save(new Receipt(code, e.id(), c.id(), at));
            ledger.append(e.id(), c.id(), code, at, "TEST");
        }
        audit.append("SIMULATION", e.name() + ": " + n + " simulated votes added by " + by);
    }
}
