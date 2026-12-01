package com.votesaathi.service;

import com.votesaathi.model.AuthSession;
import com.votesaathi.model.Officer;
import com.votesaathi.model.Officer.Role;
import com.votesaathi.repo.OfficerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

/**
 * Separate logins for election officials, replacing the old shared PIN.
 * Returning officer: everything. Presiding officer: watch turnout and run test votes.
 * Observer: read-only. Five wrong passwords lock an account for 15 minutes. Sessions last 8 hours and survive a restart.
 */
@Service
public class OfficerService {
    /** BOOTH: issue offline booth kits. IMPORT: bulk import of electors and candidates. */
    public enum Perm { VIEW, POLL, SCHEDULE, REGISTRATIONS, SIMULATE, EXPORT, TRANSLATE, BOOTH, IMPORT }

    static final Map<Role, Set<Perm>> PERMS = Map.of(
        Role.RETURNING_OFFICER, EnumSet.allOf(Perm.class),
        Role.PRESIDING_OFFICER, EnumSet.of(Perm.VIEW, Perm.SIMULATE, Perm.EXPORT, Perm.BOOTH),
        Role.OBSERVER, EnumSet.of(Perm.VIEW, Perm.EXPORT));

    public record Session(String token, String username, String displayName, Role role, Set<Perm> permissions, Instant expires) {}

    private static final Logger log = LoggerFactory.getLogger(OfficerService.class);
    private static final long SESSION_TTL_S = 8 * 3600;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final OfficerRepository officers;
    private final AuditService audit;
    private final SessionStore store;
    private final Map<Role, String> seedPasswords;

    public OfficerService(OfficerRepository officers, AuditService audit, SessionStore store,
                          @Value("${votesaathi.officers.returning-password}") String ro,
                          @Value("${votesaathi.officers.presiding-password}") String po,
                          @Value("${votesaathi.officers.observer-password}") String ob) {
        this.officers = officers; this.audit = audit; this.store = store;
        this.seedPasswords = Map.of(Role.RETURNING_OFFICER, ro, Role.PRESIDING_OFFICER, po, Role.OBSERVER, ob);
    }

    /**
     * Creates the three starter accounts on first run only. A starting password not set in the environment
     * (VOTESAATHI_RO_PASSWORD and so on) is generated at random and printed once in the start-up log.
     */
    @Transactional
    public void seed() {
        if (officers.count() > 0) return;
        create("returning", "Returning Officer", Role.RETURNING_OFFICER, "VOTESAATHI_RO_PASSWORD");
        create("presiding", "Presiding Officer", Role.PRESIDING_OFFICER, "VOTESAATHI_PO_PASSWORD");
        create("observer", "Election Observer", Role.OBSERVER, "VOTESAATHI_OBSERVER_PASSWORD");
    }

    private void create(String username, String name, Role role, String envName) {
        String pw = seedPasswords.get(role);
        if (pw == null || pw.isBlank()) {
            pw = randomPassword();
            log.warn("No {} set. Starting password for officer '{}': {}  (shown once; change it from Election office)", envName, username, pw);
        }
        officers.save(new Officer(username, name, role, bcrypt.encode(pw)));
    }

    static String randomPassword() {
        String chars = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) sb.append(chars.charAt(Hashing.RANDOM.nextInt(chars.length())));
        return sb.toString();
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Session login(String username, String password) {
        Officer o = officers.findById(username == null ? "" : username.trim().toLowerCase()).orElse(null);
        if (o == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong username or password.");
        if (o.getLockedUntil() != null && o.getLockedUntil().isAfter(Instant.now()))
            throw new ApiException(HttpStatus.LOCKED, "Too many wrong passwords. This account is locked for 15 minutes.");
        if (password == null || !bcrypt.matches(password, o.getPasswordHash())) {
            o.recordFailure(5, 900);
            audit.append("OFFICER_LOGIN_FAILED", "Failed sign-in for " + o.getUsername());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong username or password.");
        }
        o.recordSuccess();
        String token = store.open(AuthSession.Kind.OFFICER, o.getUsername(), SESSION_TTL_S, x -> x);
        Session s = session(token, o, Instant.now().plusSeconds(SESSION_TTL_S));
        audit.append("OFFICER_LOGIN", o.getDisplayName() + " (" + o.getUsername() + ") signed in");
        return s;
    }

    private static Session session(String token, Officer o, Instant expires) {
        return new Session(token, o.getUsername(), o.getDisplayName(), o.getRole(), PERMS.get(o.getRole()), expires);
    }

    public void logout(String token) { store.close(AuthSession.Kind.OFFICER, token); }

    public Session require(String token, Perm perm) {
        AuthSession a = store.live(AuthSession.Kind.OFFICER, token);
        Officer o = a == null ? null : officers.findById(a.getSubject()).orElse(null);
        if (o == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Officer sign-in required.");
        Session s = session(token, o, a.getExpiresAt());
        if (!s.permissions().contains(perm))
            throw new ApiException(HttpStatus.FORBIDDEN, "Your role is not allowed to do this.");
        return s;
    }

    @Transactional
    public void changePassword(Session s, String current, String next) {
        Officer o = officers.findById(s.username()).orElseThrow();
        if (current == null || !bcrypt.matches(current, o.getPasswordHash()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Your current password is wrong.");
        if (next == null || next.length() < 8 || next.equals(current))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a new password of at least 8 characters.");
        o.setPasswordHash(bcrypt.encode(next));
        audit.append("OFFICER_PASSWORD", s.username() + " changed their password");
    }
}
