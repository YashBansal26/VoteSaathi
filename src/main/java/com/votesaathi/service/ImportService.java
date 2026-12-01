package com.votesaathi.service;

import com.votesaathi.model.*;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Bulk import of electors and candidates from Excel (.xlsx) or CSV. Every import can be previewed first: each row is
 * checked with the same rules as the online form, and against the roll for likely duplicates. Rows with errors and
 * near-certain duplicates are skipped; the rest are added in one go and the import is written to the audit log.
 */
@Service
public class ImportService {
    private final VoterRepository voters;
    private final ImportedCandidateRepository candidates;
    private final BallotRepository ballots;
    private final ElectionService elections;
    private final CandidateRegistry registry;
    private final DuplicateService duplicates;
    private final AuditService audit;

    public ImportService(VoterRepository voters, ImportedCandidateRepository candidates, BallotRepository ballots, ElectionService elections,
                         CandidateRegistry registry, DuplicateService duplicates, AuditService audit) {
        this.voters = voters; this.candidates = candidates; this.ballots = ballots; this.elections = elections;
        this.registry = registry; this.duplicates = duplicates; this.audit = audit;
    }

    public enum Kind { VOTERS, CANDIDATES }
    /** status: OK (will be / was added), WARN (added, but check the note), SKIP (likely duplicate), ERROR. */
    public record RowResult(int row, String status, String name, String detail) {}
    public record Report(String kind, boolean committed, int rows, int added, int warnings, int skipped, int errors, List<RowResult> results) {}

    static final Map<String, List<String>> VOTER_COLS = Map.of(
        "name", List.of("name", "full name", "elector name", "voter name"),
        "dob", List.of("dob", "date of birth", "birth date", "birthdate"),
        "gender", List.of("gender", "sex"),
        "mobile", List.of("mobile", "mobile number", "phone", "mobile no"),
        "email", List.of("email", "email address", "e-mail"),
        "constituency", List.of("constituency", "assembly constituency", "ac", "ac no", "ac name"),
        "booth", List.of("booth", "part", "part no", "part number", "polling booth"),
        "epic", List.of("epic", "epic no", "epic number", "voter id"),
        "address", List.of("address"));

    static final Map<String, List<String>> CAND_COLS = Map.ofEntries(
        Map.entry("election", List.of("election")), Map.entry("constituency", List.of("constituency", "ward", "seat")),
        Map.entry("name", List.of("name", "candidate", "candidate name")), Map.entry("party", List.of("party", "party name")),
        Map.entry("partycode", List.of("party code", "party_code", "partycode", "abbreviation")), Map.entry("symbol", List.of("symbol")),
        Map.entry("age", List.of("age")), Map.entry("gender", List.of("gender", "sex")), Map.entry("education", List.of("education")),
        Map.entry("profession", List.of("profession", "occupation")),
        Map.entry("movable", List.of("movable assets", "movable_assets", "movable")),
        Map.entry("immovable", List.of("immovable assets", "immovable_assets", "immovable")),
        Map.entry("liabilities", List.of("liabilities")), Map.entry("cases", List.of("criminal cases", "criminal_cases", "cases")),
        Map.entry("casesdetail", List.of("cases detail", "cases_detail", "case details")));

    public static String template(Kind k) {
        return k == Kind.VOTERS
            ? "name,dob,gender,mobile,email,constituency,booth,epic,address\n"
              + "Kiran Patel,1994-07-19,Female,9876501234,kiran@example.com,NVP,1,,12 Station Road Navapur\n"
              + "Suresh Yadav,15-02-1987,Male,9123405678,,Sitapura East,2,,Sector 4 Sitapura East\n"
            : "election,constituency,name,party,party code,symbol,age,gender,education,profession,movable assets,immovable assets,liabilities,criminal cases,cases detail\n"
              + "LB,W04,Ritu Sharma,Independent,IND,tree,38,F,Graduate (BA),Teacher,450000,1200000,0,0,\n"
              + "LB,W17,Deepak Negi,Jan Kalyan Party,JKP,cycle,47,M,12th Pass,Shopkeeper,800000,2500000,300000,1,1 pending case: obstruction during protest\n";
    }

    private static Map<String, Integer> header(List<String> h, Map<String, List<String>> cols) {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < h.size(); i++) {
            String n = h.get(i).toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("[^a-z ]", "").trim();
            for (var e : cols.entrySet()) if (e.getValue().stream().anyMatch(a -> a.replace('_', ' ').equals(n))) idx.putIfAbsent(e.getKey(), i);
        }
        return idx;
    }

    private static String cell(List<String> row, Map<String, Integer> idx, String key) {
        Integer i = idx.get(key);
        return i == null || i >= row.size() || row.get(i) == null ? "" : row.get(i).trim();
    }

    private static final List<DateTimeFormatter> DATES = List.of(DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d-M-uuuu"), DateTimeFormatter.ofPattern("d/M/uuuu"), DateTimeFormatter.ofPattern("d.M.uuuu"));

    static LocalDate date(String s) {
        for (DateTimeFormatter f : DATES) try { return LocalDate.parse(s.trim(), f); } catch (Exception ignored) {}
        return null;
    }

    /** NVP, "12", "Navapur" or "12 · Navapur" all mean the same assembly constituency. */
    static String assembly(String s) {
        String v = s.trim().toUpperCase(Locale.ROOT);
        if (ElectionData.isAssembly(v)) return v;
        for (var e : ElectionData.ASSEMBLY.entrySet()) {
            String[] p = e.getValue().split(" · ");
            if (v.equals(p[0]) || v.equalsIgnoreCase(p[1]) || v.equalsIgnoreCase(e.getValue())) return e.getKey();
        }
        return null;
    }

    @Transactional
    public Report importFile(Kind kind, String filename, byte[] data, boolean commit, String by) {
        if (data == null || data.length == 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a file to import.");
        if (data.length > 5 * 1024 * 1024) throw new ApiException(HttpStatus.BAD_REQUEST, "The file must be smaller than 5 MB.");
        List<List<String>> rows = TableReader.read(filename, data);
        if (rows.size() < 2) throw new ApiException(HttpStatus.BAD_REQUEST, "The file needs a header row and at least one data row.");
        Report r = kind == Kind.VOTERS ? voters(rows, commit, by) : candidates(rows, commit, by);
        if (commit && r.added() > 0)
            audit.append(kind == Kind.VOTERS ? "IMPORT_VOTERS" : "IMPORT_CANDIDATES", by + " imported " + r.added() + " "
                + (kind == Kind.VOTERS ? "electors" : "candidates") + " from " + (filename == null ? "a file" : filename.replaceAll("[^\\w .-]", ""))
                + " (" + r.skipped() + " skipped, " + r.errors() + " with errors)");
        return r;
    }

    private Report voters(List<List<String>> rows, boolean commit, String by) {
        Map<String, Integer> idx = header(rows.get(0), VOTER_COLS);
        for (String need : List.of("name", "dob", "mobile", "constituency"))
            if (!idx.containsKey(need)) throw new ApiException(HttpStatus.BAD_REQUEST, "The header row needs a column called \"" + need + "\". Download the template to see the layout.");
        List<RowResult> out = new ArrayList<>();
        Set<String> inFile = new HashSet<>(), epicsInFile = new HashSet<>();
        int added = 0, warn = 0, skip = 0, err = 0;
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            int line = i + 1;
            String name = cell(row, idx, "name").replaceAll("\\s+", " "), mobile = cell(row, idx, "mobile").replaceAll("[\\s-]", "");
            if (mobile.startsWith("+91")) mobile = mobile.substring(3);
            if (mobile.length() == 11 && mobile.startsWith("0")) mobile = mobile.substring(1);
            LocalDate dob = date(cell(row, idx, "dob"));
            String ac = assembly(cell(row, idx, "constituency")), email = cell(row, idx, "email"), epic = cell(row, idx, "epic").toUpperCase(Locale.ROOT);
            String problem = null;
            if (name.length() < 3 || name.length() > 60 || !name.matches("[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]*")) problem = "Enter the full name using letters only.";
            else if (dob == null) problem = "Write the date of birth as yyyy-mm-dd or dd-mm-yyyy.";
            else if (Period.between(dob, LocalDate.now()).getYears() < 18) problem = "Under 18 years old.";
            else if (dob.isBefore(LocalDate.now().minusYears(120))) problem = "Check the date of birth.";
            else if (!mobile.matches("[6-9]\\d{9}")) problem = "Enter a valid 10-digit mobile number.";
            else if (ac == null) problem = "Unknown constituency. Use NVP, STE or RGN (or the number or name).";
            else if (!email.isEmpty() && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) problem = "Enter a valid email address or leave it empty.";
            else if (!epic.isEmpty() && !epic.matches("[A-Z]{3}\\d{7}")) problem = "An EPIC number is 3 letters and 7 digits.";
            if (problem != null) { out.add(new RowResult(line, "ERROR", name, problem)); err++; continue; }

            String bootStr = cell(row, idx, "booth");
            int booth = Hashing.RANDOM.nextInt(2);
            if (!bootStr.isEmpty()) {
                int b = -1;
                for (ElectionData.Booth x : ElectionData.BOOTHS)
                    if (x.acId().equals(ac) && (bootStr.equals(String.valueOf(x.index() + 1)) || bootStr.equals(String.valueOf(x.partNo())))) b = x.index();
                if (b < 0) { out.add(new RowResult(line, "ERROR", name, "Unknown booth. Use 1 or 2, or the part number.")); err++; continue; }
                booth = b;
            }
            String key = DuplicateService.key(name) + "|" + dob;
            if (!inFile.add(key) || (!epic.isEmpty() && !epicsInFile.add(epic))) {
                out.add(new RowResult(line, "SKIP", name, "Appears earlier in this file.")); skip++; continue;
            }
            if (!epic.isEmpty() && voters.existsById(epic)) { out.add(new RowResult(line, "SKIP", name, "EPIC " + epic + " is already on the roll.")); skip++; continue; }
            List<DuplicateService.Match> m = duplicates.check(name, dob, mobile);
            if (!m.isEmpty() && m.get(0).severity() == DuplicateService.Severity.HIGH) {
                var p = m.get(0).voters().get(1);
                out.add(new RowResult(line, "SKIP", name, "Already on the roll as " + p.epic() + " (" + p.name() + "). " + m.get(0).reason())); skip++; continue;
            }
            String note = m.isEmpty() ? null : "Check: looks like " + m.get(0).voters().get(1).epic() + " (" + m.get(0).voters().get(1).name() + ").";
            if (commit) {
                if (epic.isEmpty()) do { epic = ac + (1_000_000 + Hashing.RANDOM.nextInt(9_000_000)); } while (voters.existsById(epic) || epicsInFile.contains(epic));
                Voter v = new Voter(epic, name, dob, mobile, ac, booth);
                if (!email.isEmpty()) v.setEmail(email);
                v.setRegisteredAt(Instant.now());
                v.setSource("IMPORT");
                voters.save(v);
            }
            out.add(new RowResult(line, note == null ? "OK" : "WARN", name, (commit ? "Added as " + epic + ". " : "Will be added. ") + (note == null ? "" : note)));
            added++;
            if (note != null) warn++;
        }
        return new Report(Kind.VOTERS.name(), commit, rows.size() - 1, added, warn, skip, err, out);
    }

    static Election electionOf(String s) {
        String v = s.trim();
        for (Election e : ElectionData.ELECTIONS)
            if (e.id().equalsIgnoreCase(v) || e.name().equalsIgnoreCase(v) || e.type().equalsIgnoreCase(v.replace(' ', '_')) || e.typeLabel().equalsIgnoreCase(v)) return e;
        return null;
    }

    static Constituency constituencyOf(Election e, String s) {
        String v = s.trim();
        for (Constituency c : e.constituencies())
            if (c.id().equalsIgnoreCase(v) || String.valueOf(c.number()).equals(v) || c.name().equalsIgnoreCase(v) || (c.number() + " · " + c.name()).equalsIgnoreCase(v)) return c;
        return null;
    }

    private static long money(String s) {
        String v = s.replaceAll("[₹,\\s]", "");
        if (v.isEmpty()) return 0;
        long n = Math.round(Double.parseDouble(v));
        if (n < 0 || n > 1_000_000_000_000L) throw new NumberFormatException();
        return n;
    }

    private Report candidates(List<List<String>> rows, boolean commit, String by) {
        Map<String, Integer> idx = header(rows.get(0), CAND_COLS);
        for (String need : List.of("election", "constituency", "name", "party", "symbol"))
            if (!idx.containsKey(need)) throw new ApiException(HttpStatus.BAD_REQUEST, "The header row needs a column called \"" + need + "\". Download the template to see the layout.");
        List<RowResult> out = new ArrayList<>();
        Map<String, Set<String>> usedSymbols = new HashMap<>(), usedNames = new HashMap<>();
        Map<String, Integer> sizes = new HashMap<>();
        int added = 0, skip = 0, err = 0;
        boolean changed = false;
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            int line = i + 1;
            String name = cell(row, idx, "name").replaceAll("\\s+", " ");
            Election e = electionOf(cell(row, idx, "election"));
            if (e == null) { out.add(new RowResult(line, "ERROR", name, "Unknown election. Use VS, LS or LB.")); err++; continue; }
            Constituency c = constituencyOf(e, cell(row, idx, "constituency"));
            if (c == null) { out.add(new RowResult(line, "ERROR", name, "Unknown constituency for " + e.name() + ".")); err++; continue; }
            if (elections.status(e) != ElectionService.Status.UPCOMING || ballots.countByElectionId(e.id()) > 0) {
                out.add(new RowResult(line, "ERROR", name, "Candidates can only be added before polling starts in " + e.name() + ".")); err++; continue;
            }
            String k = e.id() + "|" + c.id();
            Set<String> syms = usedSymbols.computeIfAbsent(k, x -> { Set<String> s = new HashSet<>(); c.candidates().forEach(cc -> s.add(cc.party().symbol())); return s; });
            Set<String> names = usedNames.computeIfAbsent(k, x -> { Set<String> s = new HashSet<>(); c.candidates().forEach(cc -> s.add(DuplicateService.key(cc.name()))); return s; });
            int size = sizes.computeIfAbsent(k, x -> c.candidates().size());
            String party = cell(row, idx, "party"), code = cell(row, idx, "partycode").toUpperCase(Locale.ROOT), symbol = cell(row, idx, "symbol").toLowerCase(Locale.ROOT);
            String gender = cell(row, idx, "gender").toUpperCase(Locale.ROOT);
            gender = gender.startsWith("F") ? "F" : gender.startsWith("M") ? "M" : gender.startsWith("T") || gender.startsWith("O") ? "T" : "";
            if (code.isEmpty()) code = party.equalsIgnoreCase("Independent") ? "IND" : party.replaceAll("[^A-Za-z ]", "").trim().isEmpty() ? "" :
                Arrays.stream(party.trim().split("\\s+")).map(w -> w.substring(0, 1).toUpperCase(Locale.ROOT)).reduce("", String::concat);
            String problem = null;
            int age = 0, cases = 0;
            long mov = 0, imm = 0, liab = 0;
            try {
                age = cell(row, idx, "age").isEmpty() ? 0 : Integer.parseInt(cell(row, idx, "age"));
                cases = cell(row, idx, "cases").isEmpty() ? 0 : Integer.parseInt(cell(row, idx, "cases"));
                mov = money(cell(row, idx, "movable")); imm = money(cell(row, idx, "immovable")); liab = money(cell(row, idx, "liabilities"));
            } catch (NumberFormatException x) { problem = "Age, assets, liabilities and cases must be numbers."; }
            int minAge = "LOK_SABHA".equals(e.type()) || "VIDHAN_SABHA".equals(e.type()) ? 25 : 21;
            if (problem != null) {}
            else if (name.length() < 3 || name.length() > 60 || !name.matches("[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]*")) problem = "Enter the full name using letters only.";
            else if (party.length() < 2 || party.length() > 60) problem = "Enter the party name (or Independent).";
            else if (!code.matches("[A-Z]{2,6}") || "NOTA".equals(code)) problem = "The party code must be 2 to 6 letters.";
            else if (!ElectionData.SYMBOLS.contains(symbol)) problem = "Unknown symbol. Use one of: " + String.join(", ", ElectionData.SYMBOLS) + ".";
            else if (age < minAge || age > 120) problem = "A candidate for this election must be at least " + minAge + " years old.";
            else if (cases < 0 || cases > 500) problem = "Check the number of criminal cases.";
            else if (syms.contains(symbol)) problem = "Another candidate in this constituency already has the " + symbol + " symbol.";
            else if (names.contains(DuplicateService.key(name))) problem = "This candidate is already on this ballot.";
            else if (size >= 16) problem = "A ballot unit holds at most 16 entries including NOTA.";
            if (problem != null) { out.add(new RowResult(line, "ERROR", name, problem)); err++; continue; }
            syms.add(symbol); names.add(DuplicateService.key(name)); sizes.put(k, size + 1);
            if (commit) {
                String detail = cell(row, idx, "casesdetail");
                candidates.save(new ImportedCandidate(e.id(), c.id(), name, code, party, symbol, new ElectionData.Profile(age, gender,
                    cell(row, idx, "education"), cell(row, idx, "profession"), mov, imm, liab, cases, detail.length() > 480 ? detail.substring(0, 480) : detail), by));
                changed = true;
            }
            out.add(new RowResult(line, "OK", name, (commit ? "Added to " : "Will be added to ") + e.name() + ", " + c.number() + " · " + c.name() + "."));
            added++;
        }
        if (changed) { candidates.flush(); registry.apply(); }
        return new Report(Kind.CANDIDATES.name(), commit, rows.size() - 1, added, 0, skip, err, out);
    }
}
