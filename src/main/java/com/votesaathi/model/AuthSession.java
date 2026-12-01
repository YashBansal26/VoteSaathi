package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A sign-in kept in the database so a restart does not sign people out: an officer session, a pending OTP,
 * or a voter session. Only a SHA-256 hash of the token is stored, so the table alone cannot be used to sign in.
 */
@Entity
@Table(name = "auth_session", indexes = @Index(name = "idx_auth_session_expires", columnList = "expiresAt"))
public class AuthSession {
    public enum Kind { OFFICER, OTP, VOTER }

    @Id
    @Column(length = 64)
    private String tokenHash;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    /** Officer username, or the voter's EPIC number. */
    private String subject;
    private Instant expiresAt;
    /** OTP sessions: hash of the OTP. */
    private String secretHash;
    /** OTP sessions: wrong OTPs left. Voter sessions: face checks left. */
    private int triesLeft;
    /** Voter sessions: NONE (no registered photo), PENDING, PASSED or SKIPPED. */
    private String face;

    protected AuthSession() {}

    public AuthSession(String tokenHash, Kind kind, String subject, Instant expiresAt) {
        this.tokenHash = tokenHash; this.kind = kind; this.subject = subject; this.expiresAt = expiresAt;
    }

    public String getTokenHash() { return tokenHash; }
    public Kind getKind() { return kind; }
    public String getSubject() { return subject; }
    public Instant getExpiresAt() { return expiresAt; }
    public String getSecretHash() { return secretHash; }
    public int getTriesLeft() { return triesLeft; }
    public String getFace() { return face; }
    public AuthSession secretHash(String h) { this.secretHash = h; return this; }
    public AuthSession triesLeft(int n) { this.triesLeft = n; return this; }
    public AuthSession face(String f) { this.face = f; return this; }
}
