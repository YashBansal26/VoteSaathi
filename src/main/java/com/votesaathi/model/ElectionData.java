package com.votesaathi.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Fixed, fictional election data: three elections (Lok Sabha, Vidhan Sabha, local body),
 * their constituencies, candidates with affidavit-style profiles, parties and polling booths.
 * Every voter belongs to one assembly constituency (NVP, STE or RGN); each election's
 * constituencies "cover" one or more assembly constituencies.
 */
public final class ElectionData {
    private ElectionData() {}

    public record Party(String code, String name, String symbol) {}

    /** Self-declared affidavit summary (Form 26 style). Money in rupees. */
    public record Profile(int age, String gender, String education, String profession, long movableAssets,
                          long immovableAssets, long liabilities, int criminalCases, String casesDetail) {
        public long totalAssets() { return movableAssets + immovableAssets; }
    }

    public record Candidate(int index, String name, Party party, Profile profile) {
        public boolean isNota() { return "NOTA".equals(party.code()); }
    }

    public record Constituency(String id, int number, String name, String kind, List<String> covers, List<Candidate> candidates) {}

    public record Election(String id, String name, String type, String typeLabel, String body,
                           List<Constituency> constituencies, int startOffsetDays, int durationDays) {}

    public record Booth(String acId, int index, int partNo, String name, String address, double lat, double lon) {}

    public static final Party JPD = new Party("JPD", "Jan Pragati Dal", "kite");
    public static final Party LEM = new Party("LEM", "Lok Ekta Morcha", "lantern");
    public static final Party NNP = new Party("NNP", "Navnirman Party", "boat");
    public static final Party KSS = new Party("KSS", "Kisan Shakti Sangh", "bell");
    public static final Party IND_BOOK = new Party("IND", "Independent", "book");
    public static final Party IND_STAR = new Party("IND", "Independent", "star");
    public static final Party NOTA = new Party("NOTA", "None of the above", "nota");

    private static Profile p(int age, String g, String edu, String job, long mov, long imm, long liab, int cases, String detail) {
        return new Profile(age, g, edu, job, mov, imm, liab, cases, detail);
    }

    private static Candidate c(int i, String name, Party party, Profile prof) { return new Candidate(i, name, party, prof); }
    private static Candidate nota(int i) { return new Candidate(i, "NOTA", NOTA, null); }

    /**
     * Candidate lists are mutable so the returning officer can import extra candidates (see CandidateRegistry).
     * The built-in candidates and NOTA never change; imported ones sit between them.
     */
    private static List<Candidate> cands(Candidate... list) { return new CopyOnWriteArrayList<>(list); }

    /** Symbols the returning officer may give an imported candidate (the front end has a picture for each). */
    public static final List<String> SYMBOLS = List.of("kite", "lantern", "boat", "bell", "book", "star", "tree", "cycle", "flower", "key");

    /** Where to draw a constituency on a map: the middle of its polling booths. */
    public static double[] location(Constituency c) {
        double lat = 0, lon = 0; int n = 0;
        for (Booth b : BOOTHS) if (c.covers().contains(b.acId())) { lat += b.lat(); lon += b.lon(); n++; }
        return n == 0 ? new double[]{22.9, 78.6} : new double[]{lat / n, lon / n};
    }

    /** Assembly constituencies a voter can belong to. */
    public static final Map<String, String> ASSEMBLY = Map.of("NVP", "12 · Navapur", "STE", "27 · Sitapura East", "RGN", "41 · Rangnagar North");

    /** Polling stations, two per assembly constituency. Locations are sample points. */
    public static final List<Booth> BOOTHS = List.of(
        new Booth("NVP", 0, 45, "Govt. School, Ward 3", "Govt. Higher Secondary School, Ward 3, Station Road, Navapur", 23.5205, 77.8102),
        new Booth("NVP", 1, 46, "Panchayat Bhawan", "Gram Panchayat Bhawan, Near Hanuman Mandir, Navapur", 23.5248, 77.8169),
        new Booth("STE", 0, 112, "Community Hall, Sector 4", "Community Hall, Sector 4, Sitapura East", 23.4891, 77.8423),
        new Booth("STE", 1, 113, "Girls College", "Govt. Girls College, Room 2, College Road, Sitapura East", 23.4930, 77.8478),
        new Booth("RGN", 0, 201, "Primary School, Old Market", "Primary School, Old Market Chowk, Rangnagar North", 23.5560, 77.7804),
        new Booth("RGN", 1, 202, "Railway Colony Hall", "Railway Colony Community Hall, Rangnagar North", 23.5601, 77.7861));

    public static Booth booth(String acId, int index) {
        return BOOTHS.stream().filter(b -> b.acId().equals(acId) && b.index() == index % 2).findFirst().orElseThrow();
    }

    public static final List<Election> ELECTIONS = List.of(
        new Election("VS", "Vidhan Sabha Election 2026", "VIDHAN_SABHA", "State assembly", "Demo State Legislative Assembly", List.of(
            new Constituency("NVP", 12, "Navapur", "Assembly constituency", List.of("NVP"), cands(
                c(0, "Meera Deshpande", JPD, p(46, "F", "Post Graduate (MA Economics)", "Social worker", 3_850_000, 12_500_000, 600_000, 0, "")),
                c(1, "Arjun Rathore", LEM, p(52, "M", "Graduate (BCom)", "Business (hardware store)", 9_200_000, 41_000_000, 7_500_000, 2, "2 pending cases: unlawful assembly during a protest; defamation complaint")),
                c(2, "Salim Qureshi", NNP, p(39, "M", "Professional Graduate (LLB)", "Advocate", 1_450_000, 6_000_000, 0, 0, "")),
                c(3, "Kavita Nair", IND_BOOK, p(34, "F", "Post Graduate (MSc)", "School teacher", 620_000, 0, 150_000, 0, "")),
                nota(4))),
            new Constituency("STE", 27, "Sitapura East", "Assembly constituency", List.of("STE"), cands(
                c(0, "Rohit Verma", JPD, p(44, "M", "Graduate (BTech)", "Software consultant", 5_600_000, 18_000_000, 4_200_000, 0, "")),
                c(1, "Anjali Bose", KSS, p(57, "F", "12th Pass", "Farmer", 1_100_000, 9_500_000, 250_000, 1, "1 pending case: blocking a highway during a farmers' protest")),
                c(2, "Harpreet Gill", LEM, p(48, "M", "Doctorate (PhD Agriculture)", "Retired professor", 7_300_000, 22_000_000, 0, 0, "")),
                c(3, "Devendra Patil", IND_STAR, p(61, "M", "10th Pass", "Transport business", 14_800_000, 63_000_000, 12_000_000, 3, "3 pending cases: two land-dispute cases; one cheque bounce case")),
                nota(4))),
            new Constituency("RGN", 41, "Rangnagar North", "Assembly constituency", List.of("RGN"), cands(
                c(0, "Lakshmi Iyer", NNP, p(50, "F", "Professional Graduate (MBBS)", "Doctor", 6_900_000, 15_000_000, 2_000_000, 0, "")),
                c(1, "Faizan Ahmed", JPD, p(41, "M", "Graduate (BA)", "Former municipal councillor", 2_300_000, 8_800_000, 900_000, 1, "1 pending case: violating prohibitory orders at a rally")),
                c(2, "Sunita Yadav", KSS, p(38, "F", "Graduate (BSc Agriculture)", "Dairy co-operative manager", 980_000, 4_100_000, 300_000, 0, "")),
                nota(3)))), 0, 3),
        new Election("LS", "Lok Sabha General Election 2026", "LOK_SABHA", "Parliament", "House of the People", List.of(
            new Constituency("RPC", 7, "Rangpur", "Parliamentary constituency", List.of("NVP", "STE", "RGN"), cands(
                c(0, "Vandana Kulkarni", JPD, p(55, "F", "Post Graduate (MA Political Science)", "Two-term MLA", 11_200_000, 37_000_000, 3_100_000, 0, "")),
                c(1, "Rajesh Chauhan", LEM, p(59, "M", "Graduate (BA LLB)", "Advocate, Supreme Court", 24_500_000, 92_000_000, 18_000_000, 1, "1 pending case: alleged hate speech complaint")),
                c(2, "Dr. Imtiaz Siddiqui", NNP, p(47, "M", "Professional Post Graduate (MD Medicine)", "Physician", 8_700_000, 26_000_000, 5_000_000, 0, "")),
                c(3, "Ramesh Gowda", KSS, p(63, "M", "10th Pass", "Farmer, co-operative leader", 2_400_000, 14_000_000, 800_000, 2, "2 pending cases: rioting during land-acquisition protest; obstructing a public servant")),
                nota(4)))), 0, 7),
        new Election("LB", "Municipal Council Election 2026", "LOCAL_BODY", "Local body", "Rangpur Municipal Council", List.of(
            new Constituency("W04", 4, "Ward 4 (Navapur)", "Municipal ward", List.of("NVP"), cands(
                c(0, "Pooja Mishra", JPD, p(36, "F", "Graduate (BCom)", "Shop owner", 540_000, 2_200_000, 400_000, 0, "")),
                c(1, "Mohan Lal", LEM, p(58, "M", "8th Pass", "Contractor", 1_900_000, 7_400_000, 1_200_000, 1, "1 pending case: unauthorised construction notice under appeal")),
                c(2, "Shabana Khan", IND_BOOK, p(42, "F", "12th Pass", "Self-help group leader", 210_000, 0, 0, 0, "")),
                nota(3))),
            new Constituency("W11", 11, "Ward 11 (Sitapura)", "Municipal ward", List.of("STE"), cands(
                c(0, "Gaurav Saini", NNP, p(31, "M", "Graduate (BBA)", "Event manager", 760_000, 0, 250_000, 0, "")),
                c(1, "Rekha Devi", KSS, p(49, "F", "5th Pass", "Vegetable vendor", 95_000, 600_000, 0, 0, "")),
                c(2, "Anil Thakur", JPD, p(45, "M", "Graduate (BSc)", "Pharmacist", 1_300_000, 4_800_000, 900_000, 0, "")),
                nota(3))),
            new Constituency("W17", 17, "Ward 17 (Rangnagar)", "Municipal ward", List.of("RGN"), cands(
                c(0, "Nisha Rawat", LEM, p(29, "F", "Post Graduate (MSW)", "NGO worker", 330_000, 0, 0, 0, "")),
                c(1, "Bharat Singh", IND_STAR, p(54, "M", "10th Pass", "Transport operator", 3_600_000, 11_500_000, 2_600_000, 2, "2 pending cases: road-rage assault; motor vehicles act violation")),
                c(2, "Asha Pillai", NNP, p(40, "F", "Graduate (BA)", "Anganwadi supervisor", 410_000, 1_500_000, 100_000, 0, "")),
                nota(3)))), 3, 1));

    /** The original candidates (without NOTA) of every constituency, keyed "election|constituency". Imports never change this. */
    public static final Map<String, List<Candidate>> BUILT_IN = ELECTIONS.stream().flatMap(e -> e.constituencies().stream()
        .map(c -> Map.entry(e.id() + "|" + c.id(), c.candidates().stream().filter(k -> !k.isNota()).toList())))
        .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    public static Optional<Election> findElection(String id) {
        return ELECTIONS.stream().filter(e -> e.id().equals(id)).findFirst();
    }

    public static Election election(String id) {
        return findElection(id).orElseThrow(() -> new IllegalArgumentException("Unknown election " + id));
    }

    /** The constituency of an election that covers a voter's assembly constituency. */
    public static Constituency forVoter(Election e, String acId) {
        return e.constituencies().stream().filter(c -> c.covers().contains(acId)).findFirst().orElseThrow();
    }

    public static Optional<Constituency> findConstituency(Election e, String id) {
        return e.constituencies().stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public static boolean isAssembly(String acId) { return ASSEMBLY.containsKey(acId); }
}
