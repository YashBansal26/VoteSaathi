package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Hindi text for one English interface string: the built-in wording (SEED) or an officer's correction (OFFICER). */
@Entity
@Table(name = "translation", uniqueConstraints = @UniqueConstraint(columnNames = {"lang", "source_text"}))
public class Translation {
    public enum Origin { SEED, OFFICER }
    public enum Status { OK, NEEDS_REVIEW }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 8)
    private String lang;
    @Column(name = "source_text", nullable = false, length = 1000)
    private String sourceText;
    @Column(nullable = false, length = 3000)
    private String text;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private Origin origin;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private Status status;
    private Instant updatedAt;
    private String updatedBy;

    protected Translation() {}

    public Translation(String lang, String sourceText, String text, Origin origin, Status status, String updatedBy) {
        this.lang = lang; this.sourceText = sourceText;
        set(text, origin, status, updatedBy);
    }

    public void set(String text, Origin origin, Status status, String updatedBy) {
        this.text = text; this.origin = origin; this.status = status; this.updatedBy = updatedBy; this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getLang() { return lang; }
    public String getSourceText() { return sourceText; }
    public String getText() { return text; }
    public Origin getOrigin() { return origin; }
    public Status getStatus() { return status; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
}
