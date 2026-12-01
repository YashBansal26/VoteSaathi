package com.votesaathi.repo;

import com.votesaathi.model.BoothKit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BoothKitRepository extends JpaRepository<BoothKit, String> {
    List<BoothKit> findByElectionIdOrderByIssuedAtDesc(String electionId);
}
