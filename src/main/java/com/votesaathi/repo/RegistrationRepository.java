package com.votesaathi.repo;

import com.votesaathi.model.Registration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RegistrationRepository extends JpaRepository<Registration, String> {
    List<Registration> findByStatusOrderBySubmittedAt(Registration.Status status);
}
