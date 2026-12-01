package com.votesaathi.model;

import jakarta.persistence.*;
import java.time.Instant;

/** An election official with their own login. Passwords are stored as BCrypt hashes. */
@Entity
public class Officer {
    public enum Role { RETURNING_OFFICER, PRESIDING_OFFICER, OBSERVER }

    @Id
    private String username;
    private String displayName;
    @Enumerated(EnumType.STRING)
    private Role role;
    private String passwordHash;
    private int failedAttempts;
    private Instant lockedUntil;

    protected Officer() {}

    public Officer(String username, String displayName, Role role, String passwordHash) {
        this.username = username; this.displayName = displayName; this.role = role; this.passwordHash = passwordHash;
    }

    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public String getPasswordHash() { return passwordHash; }
    public int getFailedAttempts() { return failedAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public void setPasswordHash(String h) { this.passwordHash = h; }
    public void recordFailure(int max, long lockSeconds) {
        failedAttempts++;
        if (failedAttempts >= max) { lockedUntil = Instant.now().plusSeconds(lockSeconds); failedAttempts = 0; }
    }
    public void recordSuccess() { failedAttempts = 0; lockedUntil = null; }
}
