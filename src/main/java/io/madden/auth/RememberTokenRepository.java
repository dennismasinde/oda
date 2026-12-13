package io.madden.auth;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RememberTokenRepository extends JpaRepository<RememberToken, Long> {
    Optional<RememberToken> findBySelector(String selector);
    void deleteBySelector(String selector);
    void deleteByCustomerSub(String customerSub);
    void deleteByExpiresAtBefore(Instant cutoff);
}
