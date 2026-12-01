package com.votesaathi.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
    @JdbcTypeCode(SqlTypes.LONGVARCHAR) @Column(length = 300_000)
    private String photo;
    @Column(length = 4000)
    private String faceDescriptor;
    /** Set when the application looks like someone already on the roll (duplicate detection). */
    @Column(length = 300)
    private String duplicateWarning;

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
    public void setPhoto(String photo, String faceDescriptor) { this.photo = photo; this.faceDescriptor = faceDescriptor; }
    public String getPhoto() { return photo; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getFaceDescriptor() { return faceDescriptor; }
    public boolean isFaceReady() { return faceDescriptor != null && !faceDescriptor.isBlank(); }
    public void setDuplicateWarning(String w) { this.duplicateWarning = w; }
    public String getDuplicateWarning() { return duplicateWarning; }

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
