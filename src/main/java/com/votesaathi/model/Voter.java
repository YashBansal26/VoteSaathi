package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/** An elector on the roll. Holds whether they voted, never what they voted for. */
@Entity
public class Voter {
    @Id
    @Column(length = 10)
    private String epic;
    private String name;
    private LocalDate dob;
    private String mobile;
    private String constituencyId;
    private int booth;
    private String email;
    /** Legacy (single-election) flags, kept so old databases load; see VoterElection. */
    private boolean voted;
    private Instant votedAt;
    private boolean simulated;

    protected Voter() {}

    public Voter(String epic, String name, LocalDate dob, String mobile, String constituencyId, int booth) {
        this.epic = epic; this.name = name; this.dob = dob; this.mobile = mobile;
        this.constituencyId = constituencyId; this.booth = booth;
    }

    public void setEmail(String email) { this.email = email; }
    public String getEmail() { return email; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }

    public String getEpic() { return epic; }
    public String getName() { return name; }
    public LocalDate getDob() { return dob; }
    public String getMobile() { return mobile; }
    public String getConstituencyId() { return constituencyId; }
    public int getBooth() { return booth; }
    public boolean isVoted() { return voted; }
    public Instant getVotedAt() { return votedAt; }
    public boolean isSimulated() { return simulated; }
}
