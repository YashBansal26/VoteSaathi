package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * The outcome of one vote uploaded from an offline booth, keyed by the id the booth device gave it,
 * so a repeated upload (after a dropped connection) gets the same answer instead of counting twice.
 * Holds neither the voter nor the choice.
 */
@Entity
public class OfflineVote {
    @Id
    @Column(length = 64)
    private String clientVoteId;
    private String kitId;
    @Column(length = 24)
    private String status;
    @Column(length = 14)
    private String receipt;
    private Instant syncedAt;

    protected OfflineVote() {}

    public OfflineVote(String clientVoteId, String kitId, String status, String receipt) {
        this.clientVoteId = clientVoteId; this.kitId = kitId; this.status = status; this.receipt = receipt; this.syncedAt = Instant.now();
    }

    public String getClientVoteId() { return clientVoteId; }
    public String getKitId() { return kitId; }
    public String getStatus() { return status; }
    public String getReceipt() { return receipt; }
    public Instant getSyncedAt() { return syncedAt; }
}
