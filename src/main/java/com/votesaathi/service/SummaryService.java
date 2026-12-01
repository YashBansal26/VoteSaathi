package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Candidate;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.util.*;

/**
 * Plain-language summaries in English and Hindi: a comparison of the candidates in a constituency, and what the results
 * mean. Both are written by fixed rules from the affidavit and count data, so they work offline. When an OpenAI key is
 * set, the officer or voter can ask for an AI-written version of the same facts; it is told to stay neutral.
 */
@Service
public class SummaryService {
    private final ElectionService elections;
    private final OfficeService office;
    private final AiService ai;

    public SummaryService(ElectionService elections, OfficeService office, AiService ai) {
        this.elections = elections; this.office = office; this.ai = ai;
    }

    public record Summary(String lang, String source, List<String> points, String text, boolean aiAvailable) {}

    static String money(long n, boolean hi) {
        if (n >= 10_000_000) return "₹" + trim(n / 1e7) + (hi ? " करोड़" : " crore");
        if (n >= 100_000) return "₹" + trim(n / 1e5) + (hi ? " लाख" : " lakh");
        return "₹" + String.format(Locale.ROOT, "%,d", n);
    }

    private static String trim(double d) {
        String s = String.format(Locale.ROOT, "%.1f", d);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /** Rough rank of the education written in an affidavit (higher is more). */
    static int eduRank(String e) {
        String s = e == null ? "" : e.toLowerCase(Locale.ROOT);
        if (s.contains("doctorate") || s.contains("phd")) return 7;
        if (s.contains("post graduate") || s.contains("postgraduate")) return 6;
        if (s.contains("graduate")) return 5;
        if (s.contains("12th")) return 4;
        if (s.contains("10th")) return 3;
        if (s.contains("8th")) return 2;
        if (s.matches(".*\\b5th\\b.*")) return 1;
        return 0;
    }

    private static String join(List<String> names, boolean hi) {
        if (names.size() <= 1) return names.isEmpty() ? "" : names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + (hi ? " और " : " and ") + names.get(names.size() - 1);
    }

    public Summary candidates(String electionId, String constituencyId, String lang, boolean useAi) {
        Election e = elections.get(electionId);
        Constituency c = ElectionData.findConstituency(e, constituencyId == null ? "" : constituencyId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such constituency."));
        boolean hi = "hi".equals(lang);
        List<Candidate> real = c.candidates().stream().filter(k -> k.profile() != null).toList();
        List<String> pts = new ArrayList<>();
        if (real.isEmpty()) return new Summary(hi ? "hi" : "en", "rules", pts, "", ai.enabled());
        long women = real.stream().filter(k -> "F".equals(k.profile().gender())).count();
        Candidate young = real.stream().min(Comparator.comparingInt(k -> k.profile().age())).get();
        Candidate old = real.stream().max(Comparator.comparingInt(k -> k.profile().age())).get();
        Candidate rich = real.stream().max(Comparator.comparingLong(k -> k.profile().totalAssets())).get();
        Candidate poor = real.stream().min(Comparator.comparingLong(k -> k.profile().totalAssets())).get();
        Candidate debt = real.stream().max(Comparator.comparingLong(k -> k.profile().liabilities())).get();
        int topEdu = real.stream().mapToInt(k -> eduRank(k.profile().education())).max().orElse(0);
        List<String> mostEducated = real.stream().filter(k -> eduRank(k.profile().education()) == topEdu).map(Candidate::name).toList();
        List<Candidate> withCases = real.stream().filter(k -> k.profile().criminalCases() > 0).toList();
        int caseTotal = withCases.stream().mapToInt(k -> k.profile().criminalCases()).sum();
        String place = c.number() + " · " + c.name();

        if (hi) {
            pts.add(place + " में " + real.size() + " उम्मीदवार हैं" + (women > 0 ? ", जिनमें " + women + " महिलाएँ हैं" : "") + ", और नोटा का विकल्प भी है।");
            pts.add("सबसे युवा " + young.name() + " (" + young.profile().age() + " वर्ष) और सबसे वरिष्ठ " + old.name() + " (" + old.profile().age() + " वर्ष) हैं।");
            pts.add("सबसे ज़्यादा घोषित संपत्ति " + rich.name() + " की है (" + money(rich.profile().totalAssets(), true) + "), सबसे कम " + poor.name() + " की (" + money(poor.profile().totalAssets(), true) + ")।");
            if (debt.profile().liabilities() > 0) pts.add("सबसे ज़्यादा देनदारी " + debt.name() + " पर है (" + money(debt.profile().liabilities(), true) + ")।");
            if (topEdu > 0) pts.add("सबसे ऊँची शिक्षा: " + join(mostEducated, true) + "।");
            pts.add(withCases.isEmpty() ? "किसी भी उम्मीदवार ने लंबित आपराधिक मामला घोषित नहीं किया है।"
                : withCases.size() + " उम्मीदवारों ने कुल " + caseTotal + " लंबित आपराधिक मामले घोषित किए हैं: "
                  + join(withCases.stream().map(k -> k.name() + " (" + k.profile().criminalCases() + ")").toList(), true) + "। लंबित मामले दोष सिद्ध होना नहीं है।");
        } else {
            pts.add(place + " has " + real.size() + " candidates" + (women > 0 ? ", " + women + " of them women" : "") + ", plus the NOTA option.");
            pts.add("The youngest is " + young.name() + " (" + young.profile().age() + ") and the oldest is " + old.name() + " (" + old.profile().age() + ").");
            pts.add(rich.name() + " declares the most assets (" + money(rich.profile().totalAssets(), false) + "); " + poor.name() + " the least (" + money(poor.profile().totalAssets(), false) + ").");
            if (debt.profile().liabilities() > 0) pts.add(debt.name() + " has the largest liabilities (" + money(debt.profile().liabilities(), false) + ").");
            if (topEdu > 0) pts.add("Highest education: " + join(mostEducated, false) + ".");
            pts.add(withCases.isEmpty() ? "No candidate declares a pending criminal case."
                : withCases.size() + " candidate" + (withCases.size() > 1 ? "s declare " : " declares ") + caseTotal + " pending criminal case" + (caseTotal > 1 ? "s" : "") + ": "
                  + join(withCases.stream().map(k -> k.name() + " (" + k.profile().criminalCases() + ")").toList(), false) + ". A pending case is not a conviction.");
        }
        return finish(pts, hi, useAi, "a neutral comparison of the candidates in one constituency, for a voter. Do not recommend anyone.");
    }

    public Summary results(String electionId, String lang, boolean useAi) {
        OfficeService.Results r = office.results(electionId);
        boolean hi = "hi".equals(lang);
        List<String> pts = new ArrayList<>();
        double turnout = r.electors() == 0 ? 0 : Math.round(r.votesCast() * 1000.0 / r.electors()) / 10.0;
        String name = r.election().name();
        if (r.election().status() != ElectionService.Status.CLOSED) {
            pts.add(hi ? name + ": मतदान अभी " + (r.election().status() == ElectionService.Status.OPEN ? "जारी है" : "शुरू नहीं हुआ है") + "। गिनती मतदान बंद होने के बाद ही खुलेगी।"
                : name + ": polling is " + (r.election().status() == ElectionService.Status.OPEN ? "still open" : "not open yet") + ". The count is sealed until the poll closes.");
            pts.add(hi ? "अब तक " + r.votesCast() + " वोट पड़े हैं, यानी " + trim(turnout) + "% मतदान।" : r.votesCast() + " votes so far, a turnout of " + trim(turnout) + "%.");
            return new Summary(hi ? "hi" : "en", "rules", pts, String.join(" ", pts), ai.enabled());
        }
        pts.add(hi ? name + " में " + r.electors() + " में से " + r.votesCast() + " मतदाताओं ने वोट दिया, यानी " + trim(turnout) + "% मतदान।"
            : "In the " + name + ", " + r.votesCast() + " of " + r.electors() + " electors voted, a turnout of " + trim(turnout) + "%.");
        Map<String, Integer> seats = new LinkedHashMap<>();
        Election e = ElectionData.election(r.election().id());
        for (OfficeService.ConstResult c : r.constituencies()) {
            String place = c.number() + " · " + c.name();
            if (c.rows() == null || c.votesCast() == 0) { pts.add(hi ? place + ": कोई वोट नहीं पड़ा।" : place + ": no votes were cast."); continue; }
            List<OfficeService.Row> real = c.rows().stream().filter(x -> !"NOTA".equals(x.partyCode())).sorted((a, b) -> Long.compare(b.votes(), a.votes())).toList();
            OfficeService.Row w = real.get(0), s = real.size() > 1 ? real.get(1) : null;
            long margin = w.votes() - (s == null ? 0 : s.votes());
            double mPct = Math.round(margin * 1000.0 / c.votesCast()) / 10.0, share = Math.round(w.votes() * 1000.0 / c.votesCast()) / 10.0;
            long nota = c.rows().stream().filter(x -> "NOTA".equals(x.partyCode())).mapToLong(OfficeService.Row::votes).sum();
            double notaPct = Math.round(nota * 1000.0 / c.votesCast()) / 10.0;
            if (margin == 0) { pts.add(hi ? place + ": शीर्ष उम्मीदवारों में बराबरी, निर्णय नियमों के अनुसार होगा।" : place + ": a tie at the top, to be settled by the rules."); continue; }
            seats.merge(w.party(), 1, Integer::sum);
            boolean female = ElectionData.findConstituency(e, c.id()).flatMap(con -> con.candidates().stream().filter(k -> k.name().equals(w.name())).findFirst())
                .map(k -> k.profile() != null && "F".equals(k.profile().gender())).orElse(false);
            String kind = mPct < 5 ? (hi ? "कड़ा मुकाबला" : "a close contest") : mPct > 25 ? (hi ? "भारी जीत" : "a landslide") : (hi ? "साफ़ जीत" : "a clear win");
            if (hi) pts.add(place + ": " + w.name() + " (" + w.party() + ") " + share + "% वोट के साथ विजयी " + (female ? "रहीं" : "रहे") + "; "
                + (s == null ? "" : s.name() + " से " + margin + " वोट (" + mPct + "%) आगे, ") + kind + "।" + (notaPct >= 5 ? " नोटा को " + notaPct + "% वोट मिले।" : ""));
            else pts.add(place + ": " + w.name() + " (" + w.party() + ") won with " + share + "% of the vote, " + (s == null ? "" : margin + " votes (" + mPct + "%) ahead of " + s.name() + ", ")
                + kind + "." + (notaPct >= 5 ? " NOTA got " + notaPct + "%." : ""));
        }
        if (r.constituencies().size() > 1 && !seats.isEmpty()) {
            List<String> t = seats.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .map(x -> x.getKey() + " " + x.getValue()).toList();
            pts.add(hi ? "सीटें: " + String.join(", ", t) + "।" : "Seats: " + String.join(", ", t) + ".");
        }
        return finish(pts, hi, useAi, "a neutral summary of election results for the public. Do not speculate about reasons or praise anyone.");
    }

    private Summary finish(List<String> pts, boolean hi, boolean useAi, String what) {
        String text = String.join(" ", pts);
        if (useAi && ai.enabled()) {
            String system = "You write " + what + " The data is from VoteSaathi, a prototype with fictional candidates. Use only the facts given; "
                + "do not add any fact. Write " + (hi ? "in simple Hindi (Devanagari script)" : "in simple English") + ", 3 to 5 short sentences, no markdown, no lists.";
            String a = ai.complete(system, text, 500);
            if (a != null) return new Summary(hi ? "hi" : "en", "ai", pts, a, true);
        }
        return new Summary(hi ? "hi" : "en", "rules", pts, text, ai.enabled());
    }
}
