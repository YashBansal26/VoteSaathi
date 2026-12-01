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
    private record VoterSession(String epic, Instant expires) {}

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

    public VotingService(VoterRepository voters, VoterElectionRepository participation, BallotRepository ballots,
                         ReceiptRepository receipts, AuditService audit, ElectionService elections, OtpDeliveryService delivery) {
        this.voters = voters; this.participation = participation; this.ballots = ballots; this.receipts = receipts;
        this.audit = audit; this.elections = elections; this.delivery = delivery;
    }

    public record OtpResponse(String sessionId, String channel, String destinationHint, String demoOtp) {}
    public record VoterView(String epicMasked, String name, String constituencyId, String assembly, String pollingStation, int partNo) {}
    public record BallotOption(String electionId, String electionName, String typeLabel, String status, Instant start, Instant end,
                               String constituencyId, int constituencyNumber, String constituencyName, boolean voted) {}
    public record VoterSessionView(String voterToken, VoterView voter, List<BallotOption> ballots) {}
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
        voterSessions.put(token, new VoterSession(s.epic(), Instant.now().plusSeconds(SESSION_TTL_S)));
        return session(token);
    }

    public VoterSessionView session(String token) {
        Voter v = voters.findById(sessionEpic(token)).orElseThrow();
        return new VoterSessionView(token, view(v), options(v));
    }

    public void endSession(String token) { if (token != null) voterSessions.remove(token); }

    private String sessionEpic(String token) {
        VoterSession b = token == null ? null : voterSessions.get(token);
        if (b == null || b.expires().isBefore(Instant.now())) {
            if (token != null) voterSessions.remove(token);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Your voting session has expired. Sign in again.");
        }
        return b.epic();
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
    public CastResult cast(String token, String electionId, int candidateIndex) {
        String epic = sessionEpic(token);
        Election e = elections.get(electionId);
        if (!elections.isOpen(e)) throw new ApiException(HttpStatus.CONFLICT, "This election is not open for voting.");
        Voter v = voters.lockByEpic(epic).orElseThrow();
        if (participation.existsByEpicAndElectionId(epic, e.id()))
            throw new ApiException(HttpStatus.CONFLICT, "You have already voted in this election. One person, one vote.");
        Constituency c = ElectionData.forVoter(e, v.getConstituencyId());
        if (candidateIndex < 0 || candidateIndex >= c.candidates().size())
            throw new ApiException(HttpStatus.BAD_REQUEST, "That is not a candidate on this ballot.");

        Instant now = Instant.now();
        participation.saveAndFlush(new VoterElection(epic, e.id(), c.id(), now, false)); // unique (epic, election)
        ballots.save(new Ballot(e.id(), c.id(), candidateIndex));          // the choice, with no voter link
        String code = Hashing.receiptCode();
        receipts.save(new Receipt(code, e.id(), c.id(), now));             // the proof, with no choice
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
