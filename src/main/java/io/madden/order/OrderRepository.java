package io.madden.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsByOrderNumber(String orderNumber);

    List<CustomerOrder> findByCustomerSubOrderByCreatedAtDesc(String customerSub);

    /** Newest first; items are loaded lazily (use findWithItemsByOrderNumber for details). */
    List<CustomerOrder> findTop200ByOrderByCreatedAtDesc();

    long countByStatus(OrderStatus status);

    @EntityGraph(attributePaths = "items")
    List<CustomerOrder> findByStatusAndPaidAtGreaterThanEqual(OrderStatus status, Instant since);

    /** Paid orders that still need packing, dispatch or handover, oldest first. */
    @EntityGraph(attributePaths = "items")
    @Query("select o from CustomerOrder o where o.status = :paid and o.fulfilmentStatus <> :done order by o.paidAt")
    List<CustomerOrder> findFulfilmentQueue(@Param("paid") OrderStatus paid, @Param("done") FulfilmentStatus done);

    /** What a rider still has to deliver, oldest dispatch first. */
    @EntityGraph(attributePaths = "items")
    List<CustomerOrder> findByAssignedToIgnoreCaseAndFulfilmentStatusOrderByDispatchedAtAsc(String assignedTo, FulfilmentStatus status);

    /** A rider's latest finished deliveries (delivered or failed). */
    List<CustomerOrder> findTop30ByAssignedToIgnoreCaseAndFulfilmentStatusInOrderByDeliveryUpdatedAtDesc(
            String assignedTo, Collection<FulfilmentStatus> status);

    /** Per customer: sub, number of paid orders, total spent. */
    @Query("select o.customerSub, count(o), coalesce(sum(o.total), 0) from CustomerOrder o where o.status = :paid group by o.customerSub")
    List<Object[]> paidTotalsByCustomer(@Param("paid") OrderStatus paid);

    @Query("select o.orderNumber from CustomerOrder o where o.status = :status and o.createdAt < :before")
    List<String> findOrderNumbersByStatusAndCreatedAtBefore(@Param("status") OrderStatus status, @Param("before") Instant before);

    /** Row lock so cancelling/expiring an order and settling its payment cannot interleave. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.orderNumber = :n")
    Optional<CustomerOrder> lockByOrderNumber(@Param("n") String orderNumber);

    /** Same lock, found through a payment reference, without loading anything first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = (select p.order.id from Payment p where p.txRef = :txRef)")
    Optional<CustomerOrder> lockByPaymentTxRef(@Param("txRef") String txRef);
}
