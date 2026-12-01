package com.votesaathi.service;

import com.votesaathi.model.AuditEntry;
import com.votesaathi.repo.AuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/** Append-only, hash-chained log. Changing any past entry breaks every hash after it. */
@Service
public class AuditService {
    public static final String GENESIS = "0".repeat(64);
    private final AuditRepository repo;

    public AuditService(AuditRepository repo) { this.repo = repo; }

    @Transactional
    public synchronized AuditEntry append(String type, String detail) {
        AuditEntry last = repo.findTopByOrderBySeqDesc().orElse(null);
        String prev = last == null ? GENESIS : last.getHash();
        long seq = last == null ? 1 : last.getSeq() + 1;
        long t = System.currentTimeMillis();
        return repo.save(new AuditEntry(seq, type, detail, t, prev, hash(prev, type, detail, t)));
    }

    static String hash(String prev, String type, String detail, long t) {
        return Hashing.sha256(prev + "|" + type + "|" + detail + "|" + t);
    }

    public record ChainCheck(boolean intact, int entries, Long brokenAt) {}

    @Transactional(readOnly = true)
    public ChainCheck verify() {
        List<AuditEntry> all = repo.findAllByOrderBySeqAsc();
        String prev = GENESIS;
        for (AuditEntry e : all) {
            if (!e.getPrevHash().equals(prev)
                    || !hash(prev, e.getType(), e.getDetail(), e.getEpochMillis()).equals(e.getHash())) {
                return new ChainCheck(false, all.size(), e.getSeq());
            }
            prev = e.getHash();
        }
        return new ChainCheck(true, all.size(), null);
    }

    public List<AuditEntry> latest() { return repo.findTop10ByOrderBySeqDesc(); }
}
