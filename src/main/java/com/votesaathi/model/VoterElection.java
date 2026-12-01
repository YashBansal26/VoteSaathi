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

    protected VoterElection() {}

    public VoterElection(String epic, String electionId, String constituencyId, Instant votedAt, boolean simulated) {
        this.epic = epic; this.electionId = electionId; this.constituencyId = constituencyId;
        this.votedAt = votedAt; this.simulated = simulated;
    }

    public String getEpic() { return epic; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public Instant getVotedAt() { return votedAt; }
    public boolean isSimulated() { return simulated; }
}
