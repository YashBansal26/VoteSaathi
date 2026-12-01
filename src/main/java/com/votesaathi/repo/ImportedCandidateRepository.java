package com.votesaathi.repo;

import com.votesaathi.model.ImportedCandidate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ImportedCandidateRepository extends JpaRepository<ImportedCandidate, Long> {
    List<ImportedCandidate> findAllByOrderByIdAsc();
}
