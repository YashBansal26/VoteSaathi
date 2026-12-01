package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/** A candidate added by the returning officer through bulk import. Shown between the built-in candidates and NOTA. */
@Entity
public class ImportedCandidate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String electionId;
    private String constituencyId;
    private String name;
    private String partyCode;
    private String partyName;
    private String symbol;
    private int age;
    private String gender;
    private String education;
    private String profession;
    private long movableAssets;
    private long immovableAssets;
    private long liabilities;
    private int criminalCases;
    @Column(length = 500)
    private String casesDetail;
    private String importedBy;
    private Instant importedAt;

    protected ImportedCandidate() {}

    public ImportedCandidate(String electionId, String constituencyId, String name, String partyCode, String partyName, String symbol,
                             ElectionData.Profile p, String importedBy) {
        this.electionId = electionId; this.constituencyId = constituencyId; this.name = name; this.partyCode = partyCode;
        this.partyName = partyName; this.symbol = symbol; this.age = p.age(); this.gender = p.gender(); this.education = p.education();
        this.profession = p.profession(); this.movableAssets = p.movableAssets(); this.immovableAssets = p.immovableAssets();
        this.liabilities = p.liabilities(); this.criminalCases = p.criminalCases(); this.casesDetail = p.casesDetail();
        this.importedBy = importedBy; this.importedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getElectionId() { return electionId; }
    public String getConstituencyId() { return constituencyId; }
    public String getName() { return name; }
    public ElectionData.Party party() { return new ElectionData.Party(partyCode, partyName, symbol); }
    public ElectionData.Profile profile() {
        return new ElectionData.Profile(age, gender, education, profession, movableAssets, immovableAssets, liabilities, criminalCases,
            casesDetail == null ? "" : casesDetail);
    }
}
