package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Records that a voter took part in one election (the digital ink mark).
 * The unique constraint makes a second vote in the same election impossible at database level.
 * It never stores the choice.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"epic", "electionId"}))
public class VoterElection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String epic;
    private String electionId;
    private String constituencyId;
    private Instant votedAt;
    private boolean simulated;
    /** ONLINE, BOOTH or TEST. Null for marks made before this field existed (online). */
    @Column(length = 12)
    private String channel;
    /** Salted hash of the network address the vote came from (for spotting many voters on one device). Never the address itself. */
    @Column(length = 16)
    private String sourceHash;

    protected VoterElection() {}

    public VoterElection(String epic, String electionId, String constituencyId, Instant votedAt, boolean simulated) {
        this.epic = epic; this.electionId = electionId; this.constituencyId = constituencyId;
        this.votedAt = votedAt; this.simulated = simulated;
    }

    public VoterElection via(String channel, String sourceHash) { this.channel = channel; this.sourceHash = sourceHash; return this; }
    public String getChannel() { return channel == null ? (simulated ? "TEST" : "ONLINE") : channel; }
    public String getSourceHash() { return sourceHash; }

    public String getEpic() { return epic; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public Instant getVotedAt() { return votedAt; }
    public boolean isSimulated() { return simulated; }
}
