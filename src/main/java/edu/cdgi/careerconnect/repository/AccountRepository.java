package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.Account;
import edu.cdgi.careerconnect.entity.Types.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByEmail(String email);
    boolean existsByRole(Role role);
    List<Account> findByRoleOrderByCreatedAtDesc(Role role);
    long countByRole(Role role);
}
