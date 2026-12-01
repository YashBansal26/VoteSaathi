package com.votesaathi.service;

import com.votesaathi.model.*;
import com.votesaathi.model.ElectionData.Booth;
import com.votesaathi.model.ElectionData.Candidate;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Voter sign-in (EPIC + date of birth + OTP) and casting exactly one vote per election. */
@Service
public class VotingService {
    private static final int OTP_TRIES = 3;
    private static final long OTP_TTL_S = 300, SESSION_TTL_S = 900;
    static final int MAX_OTP_PER_WINDOW = 5;

    private record OtpSession(String epic, String otp, Instant expires, int triesLeft) {}
    /** face: NONE (no registered photo), PENDING, PASSED or SKIPPED. */
    private record VoterSession(String epic, Instant expires, String face, int faceTriesLeft) {
        VoterSession face(String f, int left) { return new VoterSession(epic, expires, f, left); }
    }
    static final int FACE_TRIES = 3;

    private final Map<String, OtpSession> otps = new ConcurrentHashMap<>();
    private final Map<String, VoterSession> voterSessions = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> otpRequests = new ConcurrentHashMap<>();

    private final VoterRepository voters;
    private final VoterElectionRepository participation;
    private final BallotRepository ballots;
    private final ReceiptRepository receipts;
    private final AuditService audit;
    private final ElectionService elections;
    private final OtpDeliveryService delivery;
    private final LedgerService ledger;
    private final FaceService faces;
    private final SignalLog signals;

    public VotingService(VoterRepository voters, VoterElectionRepository participation, BallotRepository ballots,
                         ReceiptRepository receipts, AuditService audit, ElectionService elections, OtpDeliveryService delivery,
                         LedgerService ledger, FaceService faces, SignalLog signals) {
        this.voters = voters; this.participation = participation; this.ballots = ballots; this.receipts = receipts;
        this.audit = audit; this.elections = elections; this.delivery = delivery; this.ledger = ledger; this.faces = faces; this.signals = signals;
    }

    public record OtpResponse(String sessionId, String channel, String destinationHint, String demoOtp) {}
    public record VoterView(String epicMasked, String name, String constituencyId, String assembly, String pollingStation, int partNo) {}
    public record BallotOption(String electionId, String electionName, String typeLabel, String status, Instant start, Instant end,
                               String constituencyId, int constituencyNumber, String constituencyName, boolean voted) {}
    /** face: NONE, PENDING, PASSED or SKIPPED; faceRequired: whether skipping is not allowed. */
    public record VoterSessionView(String voterToken, VoterView voter, List<BallotOption> ballots, String face, boolean faceRequired) {}
    public record FaceResult(boolean matched, String face, int triesLeft, double distance) {}
    public record CastResult(String receipt, Instant castAt, String electionId, String electionName, int serial, String candidate,
                             String party, String symbol, String constituencyName) {}

    private Voter find(String epicRaw, LocalDate dob) {
        String epic = epicRaw == null ? "" : epicRaw.trim().toUpperCase();
        if (!epic.matches("[A-Z]{3}\\d{7}"))
            throw new ApiException(HttpStatus.BAD_REQUEST, "An EPIC number is 3 letters and 7 digits.");
        return voters.findById(epic).filter(x -> x.getDob().equals(dob))
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No voter matches that EPIC number and date of birth."));
    }

    public OtpResponse requestOtp(String epicRaw, LocalDate dob) {
        Voter v = find(epicRaw, dob);
        List<BallotOption> opts = options(v);
        if (opts.stream().noneMatch(o -> o.status().equals("OPEN")))
            throw new ApiException(HttpStatus.CONFLICT, "No election is open for voting right now.");
        if (opts.stream().noneMatch(o -> o.status().equals("OPEN") && !o.voted()))
            throw new ApiException(HttpStatus.CONFLICT, "You have already voted in every open election.");
        var q = otpRequests.computeIfAbsent(v.getEpic(), k -> new ArrayDeque<>());
        synchronized (q) {
            Instant cutoff = Instant.now().minusSeconds(600);
            while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) q.pollFirst();
            if (q.size() >= MAX_OTP_PER_WINDOW)
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many OTP requests. Try again in 10 minutes.");
            q.addLast(Instant.now());
        }
        String id = UUID.randomUUID().toString(), otp = Hashing.digits(6);
        OtpDeliveryService.Delivery d = delivery.deliver(v, otp);
        otps.put(id, new OtpSession(v.getEpic(), otp, Instant.now().plusSeconds(OTP_TTL_S), OTP_TRIES));
        return new OtpResponse(id, d.channel(), d.destinationHint(), d.demoOtp());
    }

    public VoterSessionView verifyOtp(String sessionId, String otp) {
        OtpSession s = sessionId == null ? null : otps.get(sessionId);
        if (s == null || s.expires().isBefore(Instant.now())) {
            if (sessionId != null) otps.remove(sessionId);
            throw new ApiException(HttpStatus.GONE, "This OTP has expired. Start again.");
        }
        if (!s.otp().equals(otp == null ? "" : otp.trim())) {
            signals.add("OTP_WRONG", s.epic());
            int left = s.triesLeft() - 1;
            if (left <= 0) {
                otps.remove(sessionId);
                throw new ApiException(HttpStatus.GONE, "Too many wrong OTPs. Start again.");
            }
            otps.put(sessionId, new OtpSession(s.epic(), s.otp(), s.expires(), left));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong OTP. " + left + " tries left.");
        }
        otps.remove(sessionId);
        String token = UUID.randomUUID().toString();
        boolean hasFace = voters.findById(s.epic()).map(Voter::hasFace).orElse(false);
        voterSessions.put(token, new VoterSession(s.epic(), Instant.now().plusSeconds(SESSION_TTL_S), hasFace ? "PENDING" : "NONE", FACE_TRIES));
        return session(token);
    }

    public VoterSessionView session(String token) {
        VoterSession vs = live(token);
        Voter v = voters.findById(vs.epic()).orElseThrow();
        return new VoterSessionView(token, view(v), options(v), vs.face(), faces.required());
    }

    /** Compares the live camera descriptor with the registered one. Three failures end the session. */
    public FaceResult verifyFace(String token, double[] descriptor) {
        VoterSession vs = live(token);
        if (!"PENDING".equals(vs.face())) return new FaceResult(!"NONE".equals(vs.face()), vs.face(), vs.faceTriesLeft(), 0);
        Voter v = voters.findById(vs.epic()).orElseThrow();
        faces.clean(descriptor);
        double d = faces.distance(v.getFaceDescriptor(), descriptor);
        String ac = ElectionData.ASSEMBLY.get(v.getConstituencyId());
        if (d < faces.threshold()) {
            voterSessions.put(token, vs.face("PASSED", vs.faceTriesLeft()));
            audit.append("FACE_MATCH", "Face check passed for a voter of " + ac);
            return new FaceResult(true, "PASSED", vs.faceTriesLeft(), round(d));
        }
        int left = vs.faceTriesLeft() - 1;
        signals.add("FACE_FAILED", vs.epic());
        audit.append("FACE_MISMATCH", "Face check did not match for a voter of " + ac + ", " + left + " tries left");
        if (left <= 0) {
            voterSessions.remove(token);
            throw new ApiException(HttpStatus.FORBIDDEN, "Your face did not match the registered photo. Visit your polling booth to vote in person.");
        }
        voterSessions.put(token, vs.face("PENDING", left));
        return new FaceResult(false, "PENDING", left, round(d));
    }

    /** Allowed only when the face check is optional (no camera, or the face model would not load). Logged. */
    public VoterSessionView skipFace(String token, String reason) {
        VoterSession vs = live(token);
        if ("PENDING".equals(vs.face())) {
            if (faces.required()) throw new ApiException(HttpStatus.FORBIDDEN, "The face check is required for this election.");
            voterSessions.put(token, vs.face("SKIPPED", vs.faceTriesLeft()));
            String why = reason == null ? "" : reason.replaceAll("[^\\p{L}\\p{N} .,:-]", "");
            if (why.length() > 80) why = why.substring(0, 80);
            audit.append("FACE_SKIPPED", "Face check skipped by a voter" + (why.isBlank() ? "" : ": " + why));
        }
        return session(token);
    }

    private static double round(double d) { return Math.round(d * 1000) / 1000.0; }

    public void endSession(String token) { if (token != null) voterSessions.remove(token); }

    private VoterSession live(String token) {
        VoterSession b = token == null ? null : voterSessions.get(token);
        if (b == null || b.expires().isBefore(Instant.now())) {
            if (token != null) voterSessions.remove(token);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Your voting session has expired. Sign in again.");
        }
        return b;
    }

    List<BallotOption> options(Voter v) {
        Set<String> voted = new HashSet<>();
        participation.findByEpic(v.getEpic()).forEach(p -> voted.add(p.getElectionId()));
        List<BallotOption> list = new ArrayList<>();
        for (Election e : ElectionData.ELECTIONS) {
            Constituency c = ElectionData.forVoter(e, v.getConstituencyId());
            ElectionService.ElectionView ev = elections.view(e);
            list.add(new BallotOption(e.id(), e.name(), e.typeLabel(), ev.status().name(), ev.start(), ev.end(),
                c.id(), c.number(), c.name(), voted.contains(e.id())));
        }
        return list;
    }

    @Transactional
    public CastResult cast(String token, String electionId, int candidateIndex) { return cast(token, electionId, candidateIndex, null); }

    /** sourceHash: salted hash of the voter's network address, used only to spot many voters on one device. */
    @Transactional
    public CastResult cast(String token, String electionId, int candidateIndex, String sourceHash) {
        VoterSession vsn = live(token);
        if ("PENDING".equals(vsn.face()))
            throw new ApiException(HttpStatus.FORBIDDEN, "Complete the face check before voting.");
        String epic = vsn.epic();
        Election e = elections.get(electionId);
        if (!elections.isOpen(e)) throw new ApiException(HttpStatus.CONFLICT, "This election is not open for voting.");
        Voter v = voters.lockByEpic(epic).orElseThrow();
        if (participation.existsByEpicAndElectionId(epic, e.id()))
            throw new ApiException(HttpStatus.CONFLICT, "You have already voted in this election. One person, one vote.");
        Constituency c = ElectionData.forVoter(e, v.getConstituencyId());
        if (candidateIndex < 0 || candidateIndex >= c.candidates().size())
            throw new ApiException(HttpStatus.BAD_REQUEST, "That is not a candidate on this ballot.");

        Instant now = Instant.now();
        participation.saveAndFlush(new VoterElection(epic, e.id(), c.id(), now, false).via("ONLINE", sourceHash)); // unique (epic, election)
        ballots.save(new Ballot(e.id(), c.id(), candidateIndex));          // the choice, with no voter link
        String code = Hashing.receiptCode();
        receipts.save(new Receipt(code, e.id(), c.id(), now));             // the proof, with no choice
        ledger.append(e.id(), c.id(), code, now, "ONLINE");                 // public hash-chained block
        audit.append("VOTE_CAST", e.name() + ": ballot recorded in " + c.name() + ", receipt " + code);

        Candidate cand = c.candidates().get(candidateIndex);
        return new CastResult(code, now, e.id(), e.name(), candidateIndex + 1, cand.name(), cand.party().name(),
            cand.party().symbol(), c.name());
    }

    static VoterView view(Voter v) {
        Booth b = ElectionData.booth(v.getConstituencyId(), v.getBooth());
        String e = v.getEpic();
        return new VoterView(e.substring(0, 3) + "••••" + e.substring(7), v.getName(), v.getConstituencyId(),
            ElectionData.ASSEMBLY.get(v.getConstituencyId()), b.name(), b.partNo());
    }
}
