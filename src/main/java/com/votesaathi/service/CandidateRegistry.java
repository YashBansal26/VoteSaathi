package com.votesaathi.service;

import com.votesaathi.model.ElectionData;
import com.votesaathi.model.ElectionData.Candidate;
import com.votesaathi.model.ElectionData.Constituency;
import com.votesaathi.model.ElectionData.Election;
import com.votesaathi.model.ImportedCandidate;
import com.votesaathi.repo.ImportedCandidateRepository;
import org.springframework.stereotype.Service;
import java.util.*;

/**
 * Puts imported candidates onto the ballots. A ballot is always: built-in candidates, then imported ones in the
 * order they were added, then NOTA last. Ballot positions only change for elections that have no votes yet
 * (ImportService checks this), so stored ballots always point at the right candidate.
 */
@Service
public class CandidateRegistry {
    private final ImportedCandidateRepository repo;
    private final Map<String, List<Candidate>> builtIn = ElectionData.BUILT_IN;

    public CandidateRegistry(ImportedCandidateRepository repo) { this.repo = repo; }

    private static String key(String e, String c) { return e + "|" + c; }

    /** Rebuilds every ballot from the built-in list plus what is stored in the database. */
    public synchronized void apply() {
        Map<String, List<ImportedCandidate>> extra = new HashMap<>();
        for (ImportedCandidate ic : repo.findAllByOrderByIdAsc())
            extra.computeIfAbsent(key(ic.getElectionId(), ic.getConstituencyId()), k -> new ArrayList<>()).add(ic);
        for (Election e : ElectionData.ELECTIONS)
            for (Constituency c : e.constituencies()) {
                List<Candidate> list = new ArrayList<>();
                for (Candidate k : builtIn.get(key(e.id(), c.id()))) list.add(new Candidate(list.size(), k.name(), k.party(), k.profile()));
                for (ImportedCandidate ic : extra.getOrDefault(key(e.id(), c.id()), List.of()))
                    list.add(new Candidate(list.size(), ic.getName(), ic.party(), ic.profile()));
                list.add(new Candidate(list.size(), "NOTA", ElectionData.NOTA, null));
                if (!list.equals(c.candidates())) {
                    // only ballots that changed are touched; imports happen only before polling starts
                    List<Candidate> live = c.candidates();
                    synchronized (live) { live.clear(); live.addAll(list); }
                }
            }
    }
}
