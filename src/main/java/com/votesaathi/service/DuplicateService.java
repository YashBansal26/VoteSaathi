package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.Voter;
import com.votesaathi.repo.VoterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;

/**
 * Finds electors who may be on the roll twice: the same person spelled differently ("Md. Imran Khan" / "Imran Khan",
 * "Priya Menon" / "Priyaa Menon"), with day and month swapped in the date of birth, or sharing a mobile number.
 * Names are compared by how they sound (a simple phonetic key tuned for Indian names written in English) and by
 * Jaro-Winkler similarity. It only flags; an officer decides.
 */
@Service
public class DuplicateService {
    private final VoterRepository voters;

    public DuplicateService(VoterRepository voters) { this.voters = voters; }

    public enum Severity { HIGH, MEDIUM, LOW }
    public record Person(String epic, String name, LocalDate dob, String assembly, String mobileHint) {}
    public record Match(String kind, Severity severity, int score, String reason, List<Person> voters) {}
    public record Scan(int checked, int high, int medium, int low, List<Match> matches) {}

    private static final Set<String> TITLES = Set.of("mr", "mrs", "ms", "miss", "dr", "shri", "sri", "smt", "shrimati", "kumari", "kum",
        "mohd", "md", "late", "prof", "er", "adv", "capt", "col");

    /** Lower case, accents and titles removed, letters only. */
    static List<String> words(String name) {
        String n = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String w : n.split("[^\\p{L}]+")) if (!w.isEmpty() && !TITLES.contains(w)) out.add(w);
        return out;
    }

    /** How a word sounds: common spelling variations of Indian names folded together. */
    static String sound(String w) {
        String s = w;
        String[][] rules = {{"ph", "f"}, {"bh", "b"}, {"dh", "d"}, {"gh", "g"}, {"kh", "k"}, {"jh", "j"}, {"th", "t"}, {"sh", "s"},
            {"ch", "c"}, {"ck", "k"}, {"q", "k"}, {"z", "j"}, {"w", "v"}, {"x", "ks"}, {"ee", "i"}, {"ii", "i"}, {"oo", "u"},
            {"ou", "u"}, {"aa", "a"}, {"ai", "e"}, {"ey", "i"}, {"y", "i"}};
        for (String[] r : rules) s = s.replace(r[0], r[1]);
        s = s.replaceAll("(.)\\1+", "$1");            // double letters
        s = s.replaceAll("(?<=[^aeiou])h", "");        // leftover silent h
        if (s.length() > 3) s = s.replaceAll("[aeiou]$", ""); // Rama / Ram, Krishna / Krishn
        return s;
    }

    /** Sorted phonetic words, so "Kaur Gurpreet" equals "Gurpreet Kaur". */
    static String key(String name) {
        List<String> k = new ArrayList<>(words(name).stream().map(DuplicateService::sound).toList());
        Collections.sort(k);
        return String.join(" ", k);
    }

    static double jaroWinkler(String a, String b) {
        if (a.equals(b)) return 1;
        if (a.isEmpty() || b.isEmpty()) return 0;
        int range = Math.max(0, Math.max(a.length(), b.length()) / 2 - 1);
        boolean[] ma = new boolean[a.length()], mb = new boolean[b.length()];
        int m = 0;
        for (int i = 0; i < a.length(); i++)
            for (int j = Math.max(0, i - range); j < Math.min(b.length(), i + range + 1); j++)
                if (!mb[j] && a.charAt(i) == b.charAt(j)) { ma[i] = mb[j] = true; m++; break; }
        if (m == 0) return 0;
        int t = 0, k = 0;
        for (int i = 0; i < a.length(); i++) if (ma[i]) { while (!mb[k]) k++; if (a.charAt(i) != b.charAt(k)) t++; k++; }
        double jaro = (m / (double) a.length() + m / (double) b.length() + (m - t / 2.0) / m) / 3;
        int p = 0;
        while (p < Math.min(4, Math.min(a.length(), b.length())) && a.charAt(p) == b.charAt(p)) p++;
        return jaro + p * 0.1 * (1 - jaro);
    }

    /** 0-100: how alike two names are, ignoring titles, word order and common spelling differences. */
    static int nameScore(String a, String b) {
        String ka = key(a), kb = key(b);
        if (ka.isEmpty() || kb.isEmpty()) return 0;
        if (ka.equals(kb)) return 100;
        double whole = jaroWinkler(ka, kb);
        // one name may carry an extra word (a middle name or a father's name)
        Set<String> sa = new HashSet<>(List.of(ka.split(" "))), sb = new HashSet<>(List.of(kb.split(" ")));
        Set<String> small = sa.size() <= sb.size() ? sa : sb, big = small == sa ? sb : sa;
        double subset = big.containsAll(small) && small.size() >= 2 ? 0.95 : 0;
        return (int) Math.round(Math.max(whole, subset) * 100);
    }

    static boolean swappedDob(LocalDate a, LocalDate b) {
        return a != null && b != null && !a.equals(b) && a.getYear() == b.getYear()
            && a.getMonthValue() == b.getDayOfMonth() && a.getDayOfMonth() == b.getMonthValue();
    }

    private static Person person(Voter v) {
        String m = v.getMobile() == null || v.getMobile().length() < 4 ? "" : "******" + v.getMobile().substring(v.getMobile().length() - 4);
        return new Person(v.getEpic(), v.getName(), v.getDob(), ElectionData.ASSEMBLY.getOrDefault(v.getConstituencyId(), v.getConstituencyId()), m);
    }

    private static boolean realMobile(String m) { return m != null && m.matches("[6-9]\\d{9}"); }

    /** Compares two people. Null when they are clearly different people. */
    static Match compare(Voter a, Voter b) {
        int score = nameScore(a.getName(), b.getName());
        boolean sameDob = Objects.equals(a.getDob(), b.getDob()), swapped = swappedDob(a.getDob(), b.getDob());
        boolean sameMobile = realMobile(a.getMobile()) && a.getMobile().equals(b.getMobile());
        List<Person> ps = List.of(person(a), person(b));
        if (sameDob && score >= 97)
            return new Match("SAME_PERSON", Severity.HIGH, score, score < 100 ? "Same name (spelled differently) and same date of birth." : "Same name and date of birth.", ps);
        if (sameDob && score >= 88)
            return new Match("SIMILAR_NAME", Severity.MEDIUM, score, "Very similar names with the same date of birth.", ps);
        if (swapped && score >= 92)
            return new Match("DOB_SWAPPED", Severity.MEDIUM, score, "Same name; day and month of birth swapped, a common typing error.", ps);
        if (sameMobile && score >= 85)
            return new Match("SAME_MOBILE", Severity.HIGH, score, "Same mobile number and very similar names.", ps);
        if (sameMobile)
            return new Match("SHARED_MOBILE", Severity.LOW, score, "Share a mobile number. Families often do, so check before acting.", ps);
        return null;
    }

    /** Checks the whole roll (test voters excluded). Compares people born on the same day (or day/month swapped) or sharing a mobile. */
    @Transactional(readOnly = true)
    public Scan scan() {
        List<Voter> roll = voters.findBySimulatedFalseOrderByEpic();
        Map<String, List<Voter>> buckets = new HashMap<>();
        for (Voter v : roll) {
            LocalDate d = v.getDob();
            if (d != null) {
                buckets.computeIfAbsent("d" + d, k -> new ArrayList<>()).add(v);
                // also file it under the swapped date, so a swapped pair lands in one bucket
                if (d.getDayOfMonth() <= 12 && d.getDayOfMonth() != d.getMonthValue())
                    try { buckets.computeIfAbsent("d" + LocalDate.of(d.getYear(), d.getDayOfMonth(), d.getMonthValue()), k -> new ArrayList<>()).add(v); }
                    catch (java.time.DateTimeException ignored) {}
            }
            if (realMobile(v.getMobile())) buckets.computeIfAbsent("m" + v.getMobile(), k -> new ArrayList<>()).add(v);
        }
        Map<String, Match> found = new LinkedHashMap<>();
        for (List<Voter> b : buckets.values()) {
            if (b.size() < 2 || b.size() > 2000) continue;
            for (int i = 0; i < b.size(); i++)
                for (int j = i + 1; j < b.size(); j++) {
                    Voter x = b.get(i), y = b.get(j);
                    if (x.getEpic().equals(y.getEpic())) continue;
                    String pair = x.getEpic().compareTo(y.getEpic()) < 0 ? x.getEpic() + y.getEpic() : y.getEpic() + x.getEpic();
                    Match m = compare(x, y);
                    if (m != null && (!found.containsKey(pair) || found.get(pair).severity().compareTo(m.severity()) > 0)) found.put(pair, m);
                }
        }
        List<Match> list = new ArrayList<>(found.values());
        list.sort(Comparator.comparing(Match::severity).thenComparing(Comparator.comparingInt(Match::score).reversed()));
        int h = 0, md = 0, l = 0;
        for (Match m : list) switch (m.severity()) { case HIGH -> h++; case MEDIUM -> md++; default -> l++; }
        return new Scan(roll.size(), h, md, l, list);
    }

    /** Possible matches on the roll for someone about to be added (registration or import). Ignores shared mobiles alone. */
    @Transactional(readOnly = true)
    public List<Match> check(String name, LocalDate dob, String mobile) {
        Voter probe = new Voter("NEW0000000", name, dob, mobile, "NVP", 0);
        List<Match> out = new ArrayList<>();
        for (Voter v : voters.findBySimulatedFalseOrderByEpic()) {
            boolean near = Objects.equals(v.getDob(), dob) || swappedDob(v.getDob(), dob) || (realMobile(mobile) && mobile.equals(v.getMobile()));
            if (!near) continue;
            Match m = compare(probe, v);
            if (m != null && m.severity() != Severity.LOW) out.add(m);
        }
        out.sort(Comparator.comparingInt(Match::score).reversed());
        return out;
    }

    /** One line for an officer, or null when nothing looks alike. */
    public String warning(String name, LocalDate dob, String mobile) {
        List<Match> m = check(name, dob, mobile);
        if (m.isEmpty()) return null;
        Person p = m.get(0).voters().get(1);
        return "Possible duplicate of " + p.epic() + " (" + p.name() + "): " + m.get(0).reason();
    }
}
