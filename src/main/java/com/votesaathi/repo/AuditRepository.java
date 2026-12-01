package com.votesaathi.repo;

import com.votesaathi.model.AuditEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AuditRepository extends JpaRepository<AuditEntry, Long> {
    Optional<AuditEntry> findTopByOrderBySeqDesc();
    List<AuditEntry> findAllByOrderBySeqAsc();
    List<AuditEntry> findTop10ByOrderBySeqDesc();
}
