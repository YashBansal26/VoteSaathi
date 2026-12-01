package com.votesaathi.repo;

import com.votesaathi.model.Voter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface VoterRepository extends JpaRepository<Voter, String> {
    /** Row lock so two simultaneous casts for one EPIC cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Voter v where v.epic = :epic")
    Optional<Voter> lockByEpic(@Param("epic") String epic);

    long countByConstituencyIdIn(java.util.Collection<String> acIds);
    List<Voter> findByVotedTrue();
    List<Voter> findByConstituencyIdAndBoothOrderByEpic(String acId, int booth);
    boolean existsByNameIgnoreCaseAndDob(String name, java.time.LocalDate dob);
    List<Voter> findBySimulatedFalseOrderByEpic();
    long countBySimulatedFalse();
}
