package com.votesaathi.service;

import com.votesaathi.model.Officer;
import com.votesaathi.model.Officer.Role;
import com.votesaathi.repo.OfficerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Separate logins for election officials, replacing the old shared PIN.
 * Returning officer: everything. Presiding officer: watch turnout and run test votes.
 * Observer: read-only. Five wrong passwords lock an account for 15 minutes.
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

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final OfficerRepository officers;
    private final AuditService audit;
    private final Map<Role, String> seedPasswords;

    public OfficerService(OfficerRepository officers, AuditService audit,
                          @Value("${votesaathi.officers.returning-password}") String ro,
                          @Value("${votesaathi.officers.presiding-password}") String po,
                          @Value("${votesaathi.officers.observer-password}") String ob) {
        this.officers = officers; this.audit = audit;
        this.seedPasswords = Map.of(Role.RETURNING_OFFICER, ro, Role.PRESIDING_OFFICER, po, Role.OBSERVER, ob);
    }

    /** Creates the three starter accounts on first run only. */
    @Transactional
    public void seed() {
        if (officers.count() > 0) return;
        officers.save(new Officer("returning", "Returning Officer", Role.RETURNING_OFFICER, bcrypt.encode(seedPasswords.get(Role.RETURNING_OFFICER))));
        officers.save(new Officer("presiding", "Presiding Officer", Role.PRESIDING_OFFICER, bcrypt.encode(seedPasswords.get(Role.PRESIDING_OFFICER))));
        officers.save(new Officer("observer", "Election Observer", Role.OBSERVER, bcrypt.encode(seedPasswords.get(Role.OBSERVER))));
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
        String token = UUID.randomUUID().toString();
        Session s = new Session(token, o.getUsername(), o.getDisplayName(), o.getRole(), PERMS.get(o.getRole()), Instant.now().plusSeconds(8 * 3600));
        sessions.put(token, s);
        audit.append("OFFICER_LOGIN", o.getDisplayName() + " (" + o.getUsername() + ") signed in");
        return s;
    }

    public void logout(String token) { if (token != null) sessions.remove(token); }

    public Session require(String token, Perm perm) {
        Session s = token == null ? null : sessions.get(token);
        if (s == null || s.expires().isBefore(Instant.now())) {
            if (token != null) sessions.remove(token);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Officer sign-in required.");
        }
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
