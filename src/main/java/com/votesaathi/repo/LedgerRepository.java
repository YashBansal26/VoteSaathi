package com.votesaathi.repo;

import com.votesaathi.model.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {
    Optional<LedgerEntry> findTopByOrderBySeqDesc();
    List<LedgerEntry> findAllByOrderBySeqAsc();
    List<LedgerEntry> findBySeqGreaterThanOrderBySeqAsc(long seq, org.springframework.data.domain.Pageable page);
    List<LedgerEntry> findTop10ByOrderBySeqDesc();
    Optional<LedgerEntry> findFirstByReceiptHash(String receiptHash);
    long countByElectionId(String electionId);

    @Query("select l.electionId, l.constituencyId, count(l) from LedgerEntry l group by l.electionId, l.constituencyId")
    List<Object[]> countsByConstituency();
}
