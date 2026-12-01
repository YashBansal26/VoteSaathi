package com.votesaathi.repo;

import com.votesaathi.model.Ballot;
import org.springframework.data.jpa.repository.*;
import java.util.List;
import java.util.UUID;

public interface BallotRepository extends JpaRepository<Ballot, UUID> {
    @Query("select b.constituencyId, b.candidateIndex, count(b) from Ballot b where b.electionId = :e group by b.constituencyId, b.candidateIndex")
    List<Object[]> tally(String e);

    @Modifying
    @Query("update Ballot b set b.electionId = :e where b.electionId is null")
    int assignLegacy(String e);
}
