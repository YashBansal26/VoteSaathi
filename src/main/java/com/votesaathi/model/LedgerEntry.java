package com.votesaathi.model;

import jakarta.persistence.*;

/**
 * One block of the public vote ledger. Every counted ballot adds one block holding the election, the constituency,
 * a hash of the receipt code and the time, chained to the block before it:
 * hash = SHA-256(prevHash|seq|electionId|constituencyId|receiptHash|epochMillis|channel).
 * It never holds the voter or the choice, so the whole ledger can be published.
 */
@Entity
@Table(indexes = @Index(columnList = "receiptHash"))
public class LedgerEntry {
    @Id
    private long seq;
    private String electionId;
    private String constituencyId;
    @Column(length = 64)
    private String receiptHash;
    private long epochMillis;
    /** ONLINE, BOOTH (offline booth sync), TEST (officer test votes) or MIGRATED (votes cast before the ledger existed). */
    @Column(length = 12)
    private String channel;
    @Column(length = 64)
    private String prevHash;
    @Column(length = 64)
    private String hash;

    protected LedgerEntry() {}

    public LedgerEntry(long seq, String electionId, String constituencyId, String receiptHash, long epochMillis, String channel,
                       String prevHash, String hash) {
        this.seq = seq; this.electionId = electionId; this.constituencyId = constituencyId; this.receiptHash = receiptHash;
        this.epochMillis = epochMillis; this.channel = channel; this.prevHash = prevHash; this.hash = hash;
    }

    public long getSeq() { return seq; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public String getReceiptHash() { return receiptHash; }
    public long getEpochMillis() { return epochMillis; }
    public String getChannel() { return channel; }
    public String getPrevHash() { return prevHash; }
    public String getHash() { return hash; }
}
