package com.votesaathi.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
    /** When the voter was added to the roll (null for the original sample electors). */
    private Instant registeredAt;
    /** How the voter was added: SEED, REGISTRATION, IMPORT or SIMULATION. */
    @Column(length = 16)
    private String source;
    /** Small registered photo (data URL), shown to officers. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR) @Column(length = 300_000)
    private String photo;
    /** Face descriptor (128 numbers, comma-separated) computed in the browser from the registered photo. Never sent back out. */
    @Column(length = 4000)
    private String faceDescriptor;

    protected Voter() {}

    public Voter(String epic, String name, LocalDate dob, String mobile, String constituencyId, int booth) {
        this.epic = epic; this.name = name; this.dob = dob; this.mobile = mobile;
        this.constituencyId = constituencyId; this.booth = booth;
    }

    public void setEmail(String email) { this.email = email; }
    public String getEmail() { return email; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }
    public void setRegisteredAt(Instant at) { this.registeredAt = at; }
    public Instant getRegisteredAt() { return registeredAt; }
    public void setSource(String source) { this.source = source; }
    public String getSource() { return source; }
    public void setPhoto(String photo) { this.photo = photo; }
    public String getPhoto() { return photo; }
    public void setFaceDescriptor(String d) { this.faceDescriptor = d; }
    public String getFaceDescriptor() { return faceDescriptor; }
    public boolean hasFace() { return faceDescriptor != null && !faceDescriptor.isBlank(); }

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
