package io.madden.auth;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByGoogleSub(String googleSub);

    List<Customer> findTop200ByOrderByLastLoginAtDesc();

    @Query("select c from Customer c where lower(c.email) like lower(concat('%', :q, '%')) "
            + "or lower(coalesce(c.fullName, '')) like lower(concat('%', :q, '%')) "
            + "or coalesce(c.phone, '') like concat('%', :q, '%') order by c.lastLoginAt desc")
    List<Customer> search(@Param("q") String q, Pageable page);
}
