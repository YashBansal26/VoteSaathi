package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/** One link in the tamper-evident audit chain. hash = SHA-256(prevHash|type|detail|epochMillis). */
@Entity
public class AuditEntry {
    @Id
    private long seq;
    private String type;
    @Column(length = 500)
    private String detail;
    private long epochMillis;
    @Column(length = 64)
    private String prevHash;
    @Column(length = 64)
    private String hash;

    protected AuditEntry() {}

    public AuditEntry(long seq, String type, String detail, long epochMillis, String prevHash, String hash) {
        this.seq = seq; this.type = type; this.detail = detail; this.epochMillis = epochMillis;
        this.prevHash = prevHash; this.hash = hash;
    }

    public long getSeq() { return seq; }
    public String getType() { return type; }
    public String getDetail() { return detail; }
    public long getEpochMillis() { return epochMillis; }
    public Instant getTime() { return Instant.ofEpochMilli(epochMillis); }
    public String getPrevHash() { return prevHash; }
    public String getHash() { return hash; }
}
