package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/** A new-voter application (like Form 6), reviewed by the election office. */
@Entity
public class Registration {
    public enum Status { PENDING, APPROVED, REJECTED }

    @Id
    private String ref;
    private String name;
    private LocalDate dob;
    private String gender;
    private String mobile;
    private String email;
    private String constituencyId;
    private String address;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;
    private String epic;
    private Instant submittedAt;

    protected Registration() {}

    public Registration(String ref, String name, LocalDate dob, String gender, String mobile,
                        String constituencyId, String address, Instant submittedAt) {
        this.ref = ref; this.name = name; this.dob = dob; this.gender = gender; this.mobile = mobile;
        this.constituencyId = constituencyId; this.address = address; this.submittedAt = submittedAt;
    }

    public void approve(String epic) { this.status = Status.APPROVED; this.epic = epic; }
    public void setEmail(String email) { this.email = email; }
    public String getEmail() { return email; }
    public void reject() { this.status = Status.REJECTED; }

    public String getRef() { return ref; }
    public String getName() { return name; }
    public LocalDate getDob() { return dob; }
    public String getGender() { return gender; }
    public String getMobile() { return mobile; }
    public String getConstituencyId() { return constituencyId; }
    public String getAddress() { return address; }
    public Status getStatus() { return status; }
    public String getEpic() { return epic; }
    public Instant getSubmittedAt() { return submittedAt; }
}
