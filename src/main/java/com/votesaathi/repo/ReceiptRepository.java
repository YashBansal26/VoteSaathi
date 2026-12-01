package com.votesaathi.repo;

import com.votesaathi.model.Receipt;
import org.springframework.data.jpa.repository.*;
import java.util.List;

public interface ReceiptRepository extends JpaRepository<Receipt, String> {
    List<Receipt> findTop12ByOrderByCastAtDesc();
    long countByElectionId(String electionId);
    List<Receipt> findAllByOrderByCastAtAsc();

    @Modifying
    @Query("update Receipt r set r.electionId = :e where r.electionId is null")
    int assignLegacy(String e);
}
