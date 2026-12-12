package io.madden.payment;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Row-locked, so a simultaneous IPN and browser callback settle an attempt exactly once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findForUpdateByTxRef(String txRef);

    Optional<Payment> findByTxRef(String txRef);

    Optional<Payment> findByOrderTrackingId(String orderTrackingId);

    List<Payment> findByOrder_OrderNumberOrderByCreatedAtDesc(String orderNumber);

    boolean existsByOrder_OrderNumberAndStatusAndCreatedAtAfter(String orderNumber, Payment.Status status, Instant after);
}
