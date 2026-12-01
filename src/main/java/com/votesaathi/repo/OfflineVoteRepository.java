package com.votesaathi.repo;

import com.votesaathi.model.OfflineVote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfflineVoteRepository extends JpaRepository<OfflineVote, String> {
    long countByStatus(String status);
}
