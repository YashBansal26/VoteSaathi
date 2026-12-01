package com.votesaathi.service;

import com.votesaathi.model.*;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Offline booth mode. A presiding officer downloads a "booth kit" (the booth's roll, the ballot and a secret key) while
 * online. The booth device then works without internet: the officer checks each elector's ID, marks them, and the elector
 * votes on the device. Votes wait on the device until there is a connection, then go up in a batch signed with the kit key.
 *
 * Sync is safe to repeat: every vote carries an id made on the device, and a vote already processed gets the same answer
 * again. A vote is refused if the elector already voted (online or at another booth), if it was cast outside polling hours,
 * if the elector is not on this booth's roll, or if the poll has been closed. Accepted votes are stored exactly like online
 * votes (an anonymous ballot, a receipt and a ledger block); the link between elector and choice exists only on the device
 * until the upload and is never stored on the server.
 */
@Service
public class BoothSyncService {
    static final int MAX_BATCH = 500;
    private final BoothKitRepository kits;
    private final OfflineVoteRepository offline;
    private final VoterRepository voters;
    private final VoterElectionRepository participation;
    private final BallotRepository ballots;
    private final ReceiptRepository receipts;
    private final LedgerService ledger;
    private final AuditService audit;
    private final ElectionService elections;
    private final SignalLog signals;
    private final TransactionTemplate tx;

    public BoothSyncService(BoothKitRepository kits, OfflineVoteRepository offline, VoterRepository voters,
                            VoterElectionRepository participation, BallotRepository ballots, ReceiptRepository receipts,
                            LedgerService ledger, AuditService audit, ElectionService elections, SignalLog signals, TransactionTemplate tx) {
        this.kits = kits; this.offline = offline; this.voters = voters; this.participation = participation; this.ballots = ballots;
        this.receipts = receipts; this.ledger = ledger; this.audit = audit; this.elections = elections; this.signals = signals; this.tx = tx;
    }

    public record KitVoter(String epic, String name, int birthYear, boolean voted) {}
    public record Kit(String kitId, String secret, String electionId, String electionName, Instant start, Instant end, Instant expiresAt,
                      String acId, String assembly, int partNo, String station, Constituency constituency, List<KitVoter> voters) {}
    public record KitView(String kitId, String electionId, String assembly, int partNo, String station, String issuedBy, Instant issuedAt,
                          Instant lastSyncAt, int accepted, int rejected, boolean revoked) {}
    public record OfflineBallot(String id, String epic, int candidateIndex, long castAt) {}
    public record SyncRequest(String kitId, List<OfflineBallot> votes, String signature) {}
    public record Outcome(String id, String status, String receipt, String message) {}
    public record SyncResult(int accepted, int rejected, List<Outcome> outcomes) {}

    @Transactional
    public Kit issue(String electionId, String acId, int booth, String by) {
        Election e = elections.get(electionId);
        if (!ElectionData.isAssembly(acId == null ? "" : acId)) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose an assembly constituency.");
        if (booth < 0 || booth > 1) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a polling booth.");
        if (elections.status(e) == ElectionService.Status.CLOSED) throw new ApiException(HttpStatus.CONFLICT, "This election is closed.");
        ElectionService.Schedule sc = elections.schedule(e);
        byte[] key = new byte[32];
        Hashing.RANDOM.nextBytes(key);
        String secret = HexFormat.of().formatHex(key), id = "KIT-" + Hashing.receiptCode();
        Instant expires = sc.end().plus(Duration.ofHours(24)); // a day after polling ends to upload late batches
        kits.save(new BoothKit(id, e.id(), acId, booth, secret, by, Instant.now(), expires));
        ElectionData.Booth b = ElectionData.booth(acId, booth);
        Set<String> voted = new HashSet<>();
        participation.findByElectionId(e.id()).forEach(p -> voted.add(p.getEpic()));
        List<KitVoter> roll = voters.findByConstituencyIdAndBoothOrderByEpic(acId, booth).stream().filter(v -> !v.isSimulated())
            .map(v -> new KitVoter(v.getEpic(), v.getName(), v.getDob() == null ? 0 : v.getDob().getYear(), voted.contains(v.getEpic()))).toList();
        audit.append("BOOTH_KIT", e.name() + ": offline kit " + id + " issued for part " + b.partNo() + " (" + b.name() + ") by " + by);
        return new Kit(id, secret, e.id(), e.name(), sc.start(), sc.end(), expires, acId, ElectionData.ASSEMBLY.get(acId), b.partNo(), b.name(),
            ElectionData.forVoter(e, acId), roll);
    }

    @Transactional(readOnly = true)
    public List<KitView> list(String electionId) {
        return kits.findByElectionIdOrderByIssuedAtDesc(electionId).stream().map(k -> {
            ElectionData.Booth b = ElectionData.booth(k.getAcId(), k.getBooth());
            return new KitView(k.getKitId(), k.getElectionId(), ElectionData.ASSEMBLY.get(k.getAcId()), b.partNo(), b.name(), k.getIssuedBy(),
                k.getIssuedAt(), k.getLastSyncAt(), k.getAccepted(), k.getRejected(), k.isRevoked());
        }).toList();
    }

    @Transactional
    public void revoke(String kitId, String by) {
        BoothKit k = kits.findById(kitId == null ? "" : kitId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such booth kit."));
        k.revoke();
        audit.append("BOOTH_KIT_REVOKED", "Offline kit " + kitId + " revoked by " + by);
    }

    /** The exact text the device signs: the kit id, then one line per vote. */
    public static String canonical(String kitId, List<OfflineBallot> votes) {
        StringBuilder sb = new StringBuilder(kitId);
        for (OfflineBallot v : votes) sb.append('\n').append(v.id()).append('|').append(v.epic()).append('|').append(v.candidateIndex()).append('|').append(v.castAt());
        return sb.toString();
    }

    public static String sign(String secretHex, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(HexFormat.of().parseHex(secretHex), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public SyncResult sync(SyncRequest r) {
        if (r == null || r.kitId() == null || r.votes() == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Some fields are missing or in the wrong format.");
        if (r.votes().size() > MAX_BATCH) throw new ApiException(HttpStatus.BAD_REQUEST, "Upload at most " + MAX_BATCH + " votes at a time.");
        BoothKit kit = kits.findById(r.kitId()).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "This booth kit is not recognised."));
        String expected = sign(kit.getSecret(), canonical(kit.getKitId(), r.votes()));
        if (r.signature() == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), r.signature().toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            audit.append("BOOTH_SYNC_BAD_SIGNATURE", "Upload with a wrong signature for kit " + kit.getKitId());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "The upload signature is wrong. The votes were not accepted.");
        }
        if (kit.isRevoked()) throw new ApiException(HttpStatus.FORBIDDEN, "This booth kit has been revoked by the returning officer.");
        if (Instant.now().isAfter(kit.getExpiresAt())) throw new ApiException(HttpStatus.FORBIDDEN, "This booth kit has expired.");

        List<Outcome> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int ok = 0, bad = 0;
        for (OfflineBallot v : r.votes()) {
            Outcome o;
            if (v.id() == null || !v.id().matches("[A-Za-z0-9-]{8,64}") || !seen.add(v.id()))
                o = new Outcome(String.valueOf(v.id()), "REJECTED_INVALID", null, "The vote id is missing or repeated.");
            else try { o = tx.execute(s -> one(kit, v)); }
            catch (RuntimeException ex) { o = new Outcome(v.id(), "RETRY", null, "Could not be saved now. It will be sent again."); }
            out.add(o);
            if (o.status().equals("ACCEPTED")) ok++; else if (o.status().startsWith("REJECTED")) bad++;
        }
        int okF = ok, badF = bad;
        tx.executeWithoutResult(s -> {
            kits.findById(kit.getKitId()).ifPresent(k -> k.synced(okF, badF));
            if (okF + badF > 0)
                audit.append("BOOTH_SYNC", "Offline kit " + kit.getKitId() + " uploaded " + r.votes().size() + " votes: " + okF + " accepted, " + badF + " refused");
        });
        return new SyncResult(ok, bad, out);
    }

    private Outcome one(BoothKit kit, OfflineBallot v) {
        OfflineVote done = offline.findById(v.id()).orElse(null);
        if (done != null) return new Outcome(v.id(), done.getStatus(), done.getReceipt(), "Already uploaded.");
        Election e = elections.get(kit.getElectionId());
        Outcome o = check(kit, e, v);
        if (o != null) {
            offline.save(new OfflineVote(v.id(), kit.getKitId(), o.status(), null));
            return o;
        }
        String epic = v.epic().trim().toUpperCase();
        voters.lockByEpic(epic).orElseThrow();
        if (participation.existsByEpicAndElectionId(epic, e.id())) {
            signals.add("BOOTH_DUPLICATE", epic);
            audit.append("BOOTH_DUPLICATE", e.name() + ": an elector at part " + ElectionData.booth(kit.getAcId(), kit.getBooth()).partNo()
                + " had already voted; the booth vote was not counted");
            offline.save(new OfflineVote(v.id(), kit.getKitId(), "REJECTED_ALREADY_VOTED", null));
            return new Outcome(v.id(), "REJECTED_ALREADY_VOTED", null, "This elector had already voted. The booth vote was not counted.");
        }
        Constituency c = ElectionData.forVoter(e, kit.getAcId());
        Instant at = Instant.ofEpochMilli(v.castAt());
        participation.saveAndFlush(new VoterElection(epic, e.id(), c.id(), at, false).via("BOOTH", "kit:" + kit.getKitId().substring(kit.getKitId().length() - 9)));
        ballots.save(new Ballot(e.id(), c.id(), v.candidateIndex()));
        String code = Hashing.receiptCode();
        receipts.save(new Receipt(code, e.id(), c.id(), at));
        ledger.append(e.id(), c.id(), code, at, "BOOTH");
        offline.save(new OfflineVote(v.id(), kit.getKitId(), "ACCEPTED", code));
        return new Outcome(v.id(), "ACCEPTED", code, "Counted.");
    }

    /** Null when the vote may be counted; otherwise the reason it is refused. */
    private Outcome check(BoothKit kit, Election e, OfflineBallot v) {
        String epic = v.epic() == null ? "" : v.epic().trim().toUpperCase();
        Voter voter = voters.findById(epic).orElse(null);
        if (voter == null || voter.isSimulated() || !kit.getAcId().equals(voter.getConstituencyId()) || voter.getBooth() != kit.getBooth())
            return new Outcome(v.id(), "REJECTED_NOT_ON_ROLL", null, "This elector is not on this booth's roll.");
        Constituency c = ElectionData.forVoter(e, kit.getAcId());
        if (v.candidateIndex() < 0 || v.candidateIndex() >= c.candidates().size())
            return new Outcome(v.id(), "REJECTED_INVALID", null, "That is not a candidate on this ballot.");
        ElectionService.Schedule sc = elections.schedule(e);
        Instant at = Instant.ofEpochMilli(v.castAt());
        if (at.isBefore(sc.start()) || at.isAfter(sc.end()) || at.isAfter(Instant.now().plusSeconds(300)) || at.isBefore(kit.getIssuedAt().minusSeconds(60)))
            return new Outcome(v.id(), "REJECTED_OUTSIDE_HOURS", null, "The vote time is outside polling hours.");
        if (elections.status(e) == ElectionService.Status.CLOSED)
            return new Outcome(v.id(), "REJECTED_POLL_CLOSED", null, "The poll was closed before this vote was uploaded.");
        return null;
    }
}
