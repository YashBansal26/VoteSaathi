package com.votesaathi.model;

import jakarta.persistence.*;
import java.util.UUID;

/**
 * An anonymous ballot. It has a random id and no voter link or timestamp,
 * so a ballot cannot be traced back to the person who cast it (ballot secrecy).
 */
@Entity
public class Ballot {
    @Id
    private UUID id;
    /** Null only for ballots saved before multiple elections existed (migrated to "VS" at startup). */
    private String electionId;
    private String constituencyId;
    private int candidateIndex;

    protected Ballot() {}

    public Ballot(String electionId, String constituencyId, int candidateIndex) {
        this.id = UUID.randomUUID();
        this.electionId = electionId;
        this.constituencyId = constituencyId;
        this.candidateIndex = candidateIndex;
    }

    public UUID getId() { return id; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public int getCandidateIndex() { return candidateIndex; }
}
