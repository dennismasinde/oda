package io.madden.auth;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One "keep me signed in" login on one browser. The browser holds {@code selector.validator}; only a hash of the
 * validator is stored here, so a copy of this table cannot be used to sign in.
 */
@Entity
@Table(name = "remember_tokens",
        uniqueConstraints = @UniqueConstraint(name = "uk_remember_selector", columnNames = "selector"),
        indexes = @Index(name = "ix_remember_customer", columnList = "customer_sub"))
public class RememberToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 32)
    private String selector;
    @Column(nullable = false, length = 64)
    private String validatorHash;
    @Column(name = "customer_sub", nullable = false, length = 64)
    private String customerSub;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant expiresAt;

    protected RememberToken() {}

    public RememberToken(String selector, String validatorHash, String customerSub, Instant expiresAt) {
        this.selector = selector;
        this.validatorHash = validatorHash;
        this.customerSub = customerSub;
        this.expiresAt = expiresAt;
    }

    public String getSelector() { return selector; }
    public String getValidatorHash() { return validatorHash; }
    public String getCustomerSub() { return customerSub; }
    public Instant getExpiresAt() { return expiresAt; }

    /** Every use swaps in a fresh validator and pushes the expiry out again. */
    void rotate(String newValidatorHash, Instant newExpiry) {
        this.validatorHash = newValidatorHash;
        this.expiresAt = newExpiry;
    }
}
