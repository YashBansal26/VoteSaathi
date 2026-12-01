package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Public proof that a vote was counted in a constituency. Does not say for whom. */
@Entity
public class Receipt {
    @Id
    @Column(length = 14)
    private String code;
    private String electionId;
    private String constituencyId;
    private Instant castAt;

    protected Receipt() {}

    public Receipt(String code, String electionId, String constituencyId, Instant castAt) {
        this.code = code; this.electionId = electionId; this.constituencyId = constituencyId; this.castAt = castAt;
    }

    public String getCode() { return code; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public Instant getCastAt() { return castAt; }
}
