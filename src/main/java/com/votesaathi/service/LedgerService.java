package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.LedgerEntry;
import com.votesaathi.model.Receipt;
import com.votesaathi.repo.BallotRepository;
import com.votesaathi.repo.LedgerRepository;
import com.votesaathi.repo.ReceiptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

/**
 * Public, append-only vote ledger. Each counted ballot adds a block chained to the previous one by SHA-256,
 * so changing, removing or inserting any block breaks every hash after it. Anyone can download the ledger and
 * re-check the chain themselves (the Verify page does it in the browser), and a voter can find the block for
 * their own receipt. Blocks hold no voter and no choice.
 */
@Service
public class LedgerService {
    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);
    public static final String GENESIS = "0".repeat(64);
    private final LedgerRepository repo;
    private final ReceiptRepository receipts;
    private final BallotRepository ballots;

    public LedgerService(LedgerRepository repo, ReceiptRepository receipts, BallotRepository ballots) {
        this.repo = repo; this.receipts = receipts; this.ballots = ballots;
    }

    public static String receiptHash(String code) { return Hashing.sha256("receipt:" + code.trim().toUpperCase()); }

    static String blockHash(String prev, long seq, String election, String cons, String receiptHash, long t, String channel) {
        return Hashing.sha256(prev + "|" + seq + "|" + election + "|" + cons + "|" + receiptHash + "|" + t + "|" + channel);
    }

    @Transactional
    public synchronized LedgerEntry append(String electionId, String constituencyId, String receiptCode, Instant at, String channel) {
        LedgerEntry last = repo.findTopByOrderBySeqDesc().orElse(null);
        String prev = last == null ? GENESIS : last.getHash();
        long seq = last == null ? 1 : last.getSeq() + 1, t = at.toEpochMilli();
        String rh = receiptHash(receiptCode);
        return repo.save(new LedgerEntry(seq, electionId, constituencyId, rh, t, channel, prev,
            blockHash(prev, seq, electionId, constituencyId, rh, t, channel)));
    }

    /** First start with the ledger: every vote already on the bulletin board becomes a block, oldest first. */
    @Transactional
    public void backfill() {
        if (repo.count() > 0) return;
        List<Receipt> all = receipts.findAllByOrderByCastAtAsc();
        for (Receipt r : all)
            append(r.getElectionId() == null ? "VS" : r.getElectionId(), r.getConstituencyId(), r.getCode(),
                r.getCastAt() == null ? Instant.EPOCH : r.getCastAt(), "MIGRATED");
        if (!all.isEmpty()) log.info("Vote ledger created with {} blocks for earlier votes", all.size());
    }

    public record Block(long seq, String electionId, String constituencyId, String receiptHash, long epochMillis, String channel,
                        String prevHash, String hash) {
        static Block of(LedgerEntry e) {
            return new Block(e.getSeq(), e.getElectionId(), e.getConstituencyId(), e.getReceiptHash(), e.getEpochMillis(),
                e.getChannel(), e.getPrevHash(), e.getHash());
        }
    }

    public record Count(String electionId, String election, String constituencyId, String constituency, long blocks, long ballots, boolean matches) {}
    public record Check(boolean intact, long blocks, Long brokenAt, String reason, String headHash, boolean countsMatch, List<Count> counts) {}

    /** Walks the whole chain and compares the block count with the stored ballots in every constituency. */
    @Transactional(readOnly = true)
    public Check verify() {
        List<LedgerEntry> all = repo.findAllByOrderBySeqAsc();
        String prev = GENESIS;
        long expect = 1;
        Long broken = null; String reason = null;
        for (LedgerEntry e : all) {
            if (e.getSeq() != expect) { broken = e.getSeq(); reason = "A block is missing before block " + e.getSeq() + "."; break; }
            if (!e.getPrevHash().equals(prev)) { broken = e.getSeq(); reason = "Block " + e.getSeq() + " does not point to the block before it."; break; }
            if (!blockHash(prev, e.getSeq(), e.getElectionId(), e.getConstituencyId(), e.getReceiptHash(), e.getEpochMillis(), e.getChannel()).equals(e.getHash())) {
                broken = e.getSeq(); reason = "Block " + e.getSeq() + " was changed after it was written."; break;
            }
            prev = e.getHash(); expect++;
        }
        Map<String, long[]> c = new TreeMap<>();
        for (Object[] r : repo.countsByConstituency()) c.computeIfAbsent(r[0] + "|" + r[1], k -> new long[2])[0] = (Long) r[2];
        for (Object[] r : ballots.countsByConstituency()) c.computeIfAbsent(r[0] + "|" + r[1], k -> new long[2])[1] = (Long) r[2];
        List<Count> counts = new ArrayList<>();
        boolean match = true;
        for (var en : c.entrySet()) {
            String[] k = en.getKey().split("\\|");
            var e = ElectionData.findElection(k[0]).orElse(null);
            String cname = e == null ? k[1] : ElectionData.findConstituency(e, k[1]).map(ElectionData.Constituency::name).orElse(k[1]);
            boolean m = en.getValue()[0] == en.getValue()[1];
            match &= m;
            counts.add(new Count(k[0], e == null ? k[0] : e.name(), k[1], cname, en.getValue()[0], en.getValue()[1], m));
        }
        String head = all.isEmpty() ? GENESIS : all.get(all.size() - 1).getHash();
        return new Check(broken == null, all.size(), broken, reason, head, match, counts);
    }

    public String head() { return repo.findTopByOrderBySeqDesc().map(LedgerEntry::getHash).orElse(GENESIS); }

    /** A page of blocks after the given sequence number (for download and in-browser checking). */
    @Transactional(readOnly = true)
    public List<Block> page(long after, int size) {
        return repo.findBySeqGreaterThanOrderBySeqAsc(Math.max(0, after), PageRequest.of(0, Math.min(Math.max(size, 1), 2000)))
            .stream().map(Block::of).toList();
    }

    @Transactional(readOnly = true)
    public List<Block> latest() { return repo.findTop10ByOrderBySeqDesc().stream().map(Block::of).toList(); }

    @Transactional(readOnly = true)
    public Block find(String receiptCode) {
        String code = receiptCode == null ? "" : receiptCode.trim().toUpperCase();
        return repo.findFirstByReceiptHash(receiptHash(code)).map(Block::of)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That receipt is not in the vote ledger."));
    }

    public long count() { return repo.count(); }
}
