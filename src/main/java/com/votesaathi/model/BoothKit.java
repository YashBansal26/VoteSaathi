package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * An offline polling-booth kit: a download of one booth's roll and ballots for one election, plus a secret key.
 * The booth device signs every upload with that key (HMAC-SHA256), so the server only accepts votes from a kit it issued.
 */
@Entity
public class BoothKit {
    @Id
    private String kitId;
    private String electionId;
    private String acId;
    private int booth;
    @Column(length = 64)
    private String secret;
    private String issuedBy;
    private Instant issuedAt;
    private Instant expiresAt;
    private Instant lastSyncAt;
    private int accepted;
    private int rejected;
    private boolean revoked;

    protected BoothKit() {}

    public BoothKit(String kitId, String electionId, String acId, int booth, String secret, String issuedBy, Instant issuedAt, Instant expiresAt) {
        this.kitId = kitId; this.electionId = electionId; this.acId = acId; this.booth = booth; this.secret = secret;
        this.issuedBy = issuedBy; this.issuedAt = issuedAt; this.expiresAt = expiresAt;
    }

    public void synced(int ok, int bad) { lastSyncAt = Instant.now(); accepted += ok; rejected += bad; }
    public void revoke() { revoked = true; }

    public String getKitId() { return kitId; }
    public String getElectionId() { return electionId; }
    public String getAcId() { return acId; }
    public int getBooth() { return booth; }
    public String getSecret() { return secret; }
    public String getIssuedBy() { return issuedBy; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getLastSyncAt() { return lastSyncAt; }
    public int getAccepted() { return accepted; }
    public int getRejected() { return rejected; }
    public boolean isRevoked() { return revoked; }
}
