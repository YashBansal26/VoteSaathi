package com.votesaathi.repo;

import com.votesaathi.model.VoterElection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;
import java.util.List;

public interface VoterElectionRepository extends JpaRepository<VoterElection, Long> {
    boolean existsByEpicAndElectionId(String epic, String electionId);
    List<VoterElection> findByEpic(String epic);
    long countByElectionId(String electionId);
    long countByElectionIdAndConstituencyId(String electionId, String constituencyId);

    @Query("select v.constituencyId, v.votedAt from VoterElection v where v.electionId = :e and v.votedAt >= :from")
    List<Object[]> votesSince(String e, Instant from);

    List<VoterElection> findByElectionId(String electionId);
}
