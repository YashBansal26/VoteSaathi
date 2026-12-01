package com.votesaathi.service;

import com.votesaathi.model.AuthSession;
import com.votesaathi.model.AuthSession.Kind;
import com.votesaathi.repo.AuthSessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.UUID;

/**
 * Officer sessions, pending OTPs and voter sessions, kept in the database so they survive a restart.
 * Tokens are random UUIDs given to the browser; only their SHA-256 hash is stored. Expired rows are removed every 10 minutes.
 */
@Service
public class SessionStore {
    private final AuthSessionRepository repo;

    public SessionStore(AuthSessionRepository repo) { this.repo = repo; }

    static String key(String token) { return Hashing.sha256("session|" + token); }

    /** Saves a new session and returns the token for the browser. */
    public String open(Kind kind, String subject, long ttlSeconds, java.util.function.UnaryOperator<AuthSession> setup) {
        String token = UUID.randomUUID().toString();
        repo.save(setup.apply(new AuthSession(key(token), kind, subject, Instant.now().plusSeconds(ttlSeconds))));
        return token;
    }

    /** The live session of this kind for the token, or null if there is none or it has expired. */
    public AuthSession live(Kind kind, String token) {
        if (token == null || token.isBlank()) return null;
        AuthSession s = repo.findById(key(token)).orElse(null);
        if (s == null || s.getKind() != kind) return null;
        if (s.getExpiresAt().isBefore(Instant.now())) {
            repo.delete(s);
            return null;
        }
        return s;
    }

    public void save(AuthSession s) { repo.save(s); }

    public void close(AuthSession s) { if (s != null) repo.delete(s); }

    public void close(Kind kind, String token) { close(live(kind, token)); }

    @Scheduled(fixedDelay = 600_000, initialDelay = 60_000)
    public void removeExpired() { repo.deleteExpired(Instant.now()); }
}
