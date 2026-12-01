package com.votesaathi.service;

import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.repo.VoterElectionRepository;
import com.votesaathi.repo.VoterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Predicts final turnout from the hourly numbers so far. Two estimates are blended:
 *  1. Curve: polling follows a daily rhythm (quiet at night, busy mid-morning and early evening) and the first day is the
 *     busiest. From that rhythm we know what share of the final turnout "should" be in by now, so final = so far / share.
 *  2. Trend: the pace of the last three hours, adjusted for the time of day, carried on to the close.
 * The range narrows as more of the poll has passed. Turnout can never go below what is already in, or above 100%.
 */
@Service
public class TurnoutForecastService {
    /** Relative busyness of each hour of the day (IST), shaped like a typical Indian polling day. */
    static final double[] HOUR = {0.05, 0.03, 0.02, 0.02, 0.03, 0.10, 0.35, 0.80, 1.10, 1.25, 1.20, 1.05,
        0.90, 0.80, 0.85, 0.95, 1.05, 1.10, 0.95, 0.70, 0.45, 0.30, 0.18, 0.10};
    /** Each later day of a multi-day poll is a little quieter than the one before. */
    static final double DAY_DECAY = 0.8;

    private final VoterElectionRepository participation;
    private final VoterRepository voters;
    private final ElectionService elections;
    private final MlClient ml;

    public TurnoutForecastService(VoterElectionRepository participation, VoterRepository voters, ElectionService elections, MlClient ml) {
        this.participation = participation; this.voters = voters; this.elections = elections; this.ml = ml;
    }

    /** The ML model's turnout prediction made from constituency facts alone (no votes needed). */
    public record MlPrior(double pct, double low, double high, String model) {}

    public record Point(Instant hour, double pct, boolean predicted) {}
    public record Part(String constituencyId, String name, double nowPct, double predictedPct) {}
    public record Forecast(String electionId, String status, String confidence, long electors, long votesSoFar, double nowPct,
                           Double predictedPct, Double lowPct, Double highPct, double elapsedPct, Instant closesAt, String explanation,
                           List<Point> curve, List<Part> constituencies, MlPrior mlPrior) {}

    static double weight(ZonedDateTime hourStart, ZonedDateTime pollStart) {
        long day = ChronoUnit.DAYS.between(pollStart.toLocalDate(), hourStart.toLocalDate());
        return HOUR[hourStart.getHour()] * Math.pow(DAY_DECAY, Math.max(0, day));
    }

    /** The prediction for one series of vote times. Package-private for tests. */
    static double[] predict(List<Instant> votes, long electors, Instant start, Instant end, Instant now) {
        ZonedDateTime s = start.atZone(ElectionService.IST).truncatedTo(ChronoUnit.HOURS), z = s;
        double total = 0, done = 0, lastW = 0;
        long cast = votes.stream().filter(t -> !t.isAfter(now)).count(), last3 = votes.stream().filter(t -> !t.isAfter(now) && t.isAfter(now.minus(Duration.ofHours(3)))).count();
        while (z.toInstant().isBefore(end)) {
            Instant a = z.toInstant(), b = z.plusHours(1).toInstant();
            double w = weight(z, s), frac = 1;
            if (a.isBefore(start)) frac = Math.max(0, Duration.between(start, b).toSeconds() / 3600.0);
            if (b.isAfter(end)) frac = Math.min(frac, Math.max(0, Duration.between(a, end).toSeconds() / 3600.0));
            double ww = w * frac;
            total += ww;
            if (!b.isAfter(now)) done += ww;
            else if (a.isBefore(now)) done += ww * Duration.between(a, now).toSeconds() / 3600.0;
            if (b.isAfter(now.minus(Duration.ofHours(3))) && a.isBefore(now)) {
                Instant from = a.isBefore(now.minus(Duration.ofHours(3))) ? now.minus(Duration.ofHours(3)) : a, to = b.isAfter(now) ? now : b;
                lastW += w * Duration.between(from, to).toSeconds() / 3600.0;
            }
            z = z.plusHours(1);
        }
        double share = total == 0 ? 1 : Math.min(1, done / total);
        double curve = share <= 0 ? cast : cast / share;
        double rate = lastW <= 0 ? 0 : last3 / lastW;      // votes per unit of "busyness"
        double trend = cast + rate * (total - done);
        double blend = share < 0.1 ? 0.3 * curve + 0.7 * trend : 0.5 * curve + 0.5 * trend;
        double mid = Math.max(cast, Math.min(electors, blend));
        double spread = (mid - cast) * (0.15 + 0.35 * (1 - share));
        double lo = Math.max(cast, mid - spread), hi = Math.min(electors, mid + spread);
        return new double[]{cast, mid, lo, hi, share, total, done};
    }

    private static double pct(double a, long b) { return b == 0 ? 0 : Math.round(a * 1000.0 / b) / 10.0; }

    @Transactional(readOnly = true)
    public Forecast forecast(String electionId) {
        Election e = elections.get(electionId);
        ElectionService.Schedule sc = elections.schedule(e);
        ElectionService.Status st = elections.status(e);
        Instant now = Instant.now();
        Map<String, List<Instant>> times = new HashMap<>();
        List<Instant> all = new ArrayList<>();
        for (Object[] r : participation.votesSince(e.id(), Instant.EPOCH)) {
            Instant t = (Instant) r[1];
            if (t == null) continue;
            times.computeIfAbsent((String) r[0], k -> new ArrayList<>()).add(t);
            all.add(t);
        }
        Map<String, Long> el = new HashMap<>();
        long electors = 0;
        for (Constituency c : e.constituencies()) { long n = voters.countByConstituencyIdIn(c.covers()); el.put(c.id(), n); electors += n; }
        long cast = all.size();
        if (st == ElectionService.Status.UPCOMING)
            return new Forecast(e.id(), st.name(), "NONE", electors, 0, 0, null, null, null, 0, sc.end(),
                "Polling has not started, so there is nothing to predict from yet.", List.of(), List.of(), null);
        if (st == ElectionService.Status.CLOSED) {
            List<Part> parts = e.constituencies().stream().map(c -> {
                double p = pct(times.getOrDefault(c.id(), List.of()).size(), el.get(c.id()));
                return new Part(c.id(), c.number() + " · " + c.name(), p, p);
            }).toList();
            double p = pct(cast, electors);
            return new Forecast(e.id(), st.name(), "FINAL", electors, cast, p, p, p, p, 100, sc.end(),
                "The poll is closed. This is the final turnout.", List.of(), parts, null);
        }
        double[] f = predict(all, electors, sc.start(), sc.end(), now);
        double share = f[4];
        String conf = cast < 10 || share < 0.1 ? "LOW" : share < 0.5 ? "MEDIUM" : "HIGH";
        List<Part> parts = new ArrayList<>();
        for (Constituency c : e.constituencies()) {
            List<Instant> t = times.getOrDefault(c.id(), List.of());
            double[] g = predict(t, el.get(c.id()), sc.start(), sc.end(), now);
            parts.add(new Part(c.id(), c.number() + " · " + c.name(), pct(g[0], el.get(c.id())), pct(g[1], el.get(c.id()))));
        }
        // a curve: actual cumulative turnout for the past hours, then the expected path to the close
        List<Point> curve = new ArrayList<>();
        ZonedDateTime s = sc.start().atZone(ElectionService.IST).truncatedTo(ChronoUnit.HOURS);
        long hours = Math.max(1, Duration.between(s.toInstant(), sc.end()).toHours() + 1);
        int step = (int) Math.max(1, Math.ceil(hours / 48.0));
        List<Instant> sorted = new ArrayList<>(all);
        Collections.sort(sorted);
        double remainingW = f[5] - f[6], extra = f[1] - f[0], acc = 0;
        int k = 0;
        for (ZonedDateTime z = s; z.toInstant().isBefore(sc.end().plusSeconds(1)); z = z.plusHours(step)) {
            Instant h = z.plusHours(step).toInstant();
            if (h.isAfter(sc.end())) h = sc.end();
            if (!h.isAfter(now)) {
                while (k < sorted.size() && !sorted.get(k).isAfter(h)) k++;
                curve.add(new Point(h, pct(k, electors), false));
            } else {
                for (ZonedDateTime y = z; y.isBefore(z.plusHours(step)) && y.toInstant().isBefore(sc.end()); y = y.plusHours(1)) {
                    Instant a = y.toInstant().isBefore(now) ? now : y.toInstant();
                    Instant b = y.plusHours(1).toInstant().isAfter(sc.end()) ? sc.end() : y.plusHours(1).toInstant();
                    if (b.isAfter(a)) acc += weight(y, s) * Duration.between(a, b).toSeconds() / 3600.0;
                }
                double add = remainingW <= 0 ? 0 : extra * Math.min(1, acc / remainingW);
                curve.add(new Point(h, pct(f[0] + add, electors), true));
            }
            if (h.equals(sc.end())) break;
        }
        // early in the poll there is little to go on, so lean on the ML model's prior (if the ML service is running)
        MlPrior prior = null;
        double mid = f[1], lo = f[2], hi = f[3];
        if (share < 0.3 && electors > 0) {
            Map<String, double[]> ml = mlPrior(e, el, sc.start(), now);
            if (ml != null) {
                double w = 1 - share / 0.3, p = 0, pl = 0, ph = 0;
                for (Constituency c : e.constituencies()) {
                    double[] x = ml.get(c.id());
                    if (x == null) { ml = null; break; }
                    p += x[0] * el.get(c.id()); pl += x[1] * el.get(c.id()); ph += x[2] * el.get(c.id());
                }
                if (ml != null) {
                    prior = new MlPrior(Math.round(p / electors * 10) / 10.0, Math.round(pl / electors * 10) / 10.0, Math.round(ph / electors * 10) / 10.0, "ML");
                    mid = Math.max(f[0], Math.min(electors, w * p / 100 + (1 - w) * f[1]));
                    lo = Math.max(f[0], Math.min(mid, w * pl / 100 + (1 - w) * f[2]));
                    hi = Math.min(electors, Math.max(mid, w * ph / 100 + (1 - w) * f[3]));
                    for (int i = 0; i < parts.size(); i++) {
                        Part pt = parts.get(i);
                        double[] x = ml.get(pt.constituencyId());
                        double blended = Math.max(pt.nowPct(), Math.min(100, w * x[0] + (1 - w) * pt.predictedPct()));
                        parts.set(i, new Part(pt.constituencyId(), pt.name(), pt.nowPct(), Math.round(blended * 10) / 10.0));
                    }
                }
            }
        }
        String why = "Based on " + cast + " votes so far, with " + Math.round(share * 100) + "% of the expected polling activity already past. "
            + "It blends the usual daily rhythm of polling with the pace of the last three hours.";
        return new Forecast(e.id(), st.name(), conf, electors, cast, pct(cast, electors), pct(mid, electors), pct(lo, electors), pct(hi, electors),
            Math.round(share * 1000) / 10.0, sc.end(), why, curve, parts, prior);
    }

    /** constituency id -> {predicted, low, high} percent from the ML service, or null when it is off. */
    private Map<String, double[]> mlPrior(Election e, Map<String, Long> electors, Instant start, Instant now) {
        if (!ml.configured()) return null;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Constituency c : e.constituencies()) {
            long booths = com.votesaathi.model.ElectionData.BOOTHS.stream().filter(b -> c.covers().contains(b.acId())).count();
            Map<String, Object> r = new HashMap<>();
            r.put("id", c.id());
            r.put("state", "Madhya Pradesh"); // the sample constituencies sit near Vidisha
            r.put("category", "GEN");
            r.put("electors", electors.get(c.id()));
            r.put("electors_per_station", booths == 0 ? null : (double) electors.get(c.id()) / booths);
            r.put("candidates", c.candidates().stream().filter(k -> !k.isNota()).count());
            r.put("days_into_schedule", Math.max(0, Duration.between(start, now).toHours() / 24.0));
            rows.add(r);
        }
        var res = ml.predictTurnout(rows);
        if (res == null) return null;
        Map<String, double[]> out = new HashMap<>();
        for (var x : res.path("results"))
            out.put(x.path("id").asText(), new double[]{x.path("predicted_pct").asDouble(), x.path("low_pct").asDouble(), x.path("high_pct").asDouble()});
        return out.isEmpty() ? null : out;
    }
}
