package io.madden.payment;

import io.madden.order.CustomerOrder;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * One row per Pesapal payment attempt. An order can have several (e.g. a retry after a
 * failure); each needs its own merchant reference because Pesapal rejects duplicates.
 */
@Entity
@Table(name = "payments", indexes = @Index(columnList = "order_tracking_id"))
public class Payment {

    public enum Status { PENDING, SUCCEEDED, FAILED, AMOUNT_MISMATCH }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false, length = 64)
    private String txRef;

    @Column(name = "order_tracking_id")
    private String orderTrackingId;
    private String confirmationCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private CustomerOrder order;

    @Column(nullable = false)
    private long amount;
    @Column(nullable = false, length = 8)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = createdAt;

    protected Payment() {}

    public Payment(String txRef, CustomerOrder order, long amount, String currency) {
        this.txRef = txRef;
        this.order = order;
        this.amount = amount;
        this.currency = currency;
    }

    public void attachOrderTrackingId(String id) { this.orderTrackingId = id; touch(); }
    public void markSucceeded(String code) { this.confirmationCode = code; this.status = Status.SUCCEEDED; touch(); }
    public void markFailed() { this.status = Status.FAILED; touch(); }
    /** Pesapal says paid, but amount/currency differ from what we asked for: needs a human. */
    public void markAmountMismatch(String code) { this.confirmationCode = code; this.status = Status.AMOUNT_MISMATCH; touch(); }
    private void touch() { this.updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getTxRef() { return txRef; }
    public String getOrderTrackingId() { return orderTrackingId; }
    public String getConfirmationCode() { return confirmationCode; }
    public CustomerOrder getOrder() { return order; }
    public long getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
