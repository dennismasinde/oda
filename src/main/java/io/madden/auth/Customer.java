package io.madden.auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Google's stable per-account id ("sub" claim). */
    @Column(nullable = false, unique = true, updatable = false, length = 64)
    private String googleSub;

    @Column(nullable = false)
    private String email;
    private String fullName;
    @Column(length = 1024)
    private String pictureUrl;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant lastLoginAt;

    /** Last phone number and date of birth given at checkout (the date of birth is checked every order). */
    @Column(length = 16)
    private String phone;
    private LocalDate dateOfBirth;

    /** A blocked customer cannot sign in or place orders. */
    @Column(nullable = false)
    private boolean blocked;
    @Column(length = 300)
    private String blockedReason;
    private Instant blockedAt;
    @Column(length = 320)
    private String blockedBy;

    protected Customer() {}

    public Customer(String googleSub, String email, String fullName, String pictureUrl) {
        this.googleSub = googleSub;
        this.email = email;
        this.fullName = fullName;
        this.pictureUrl = pictureUrl;
        this.createdAt = Instant.now();
        this.lastLoginAt = this.createdAt;
    }

    public void touchLogin(String email, String fullName, String pictureUrl) {
        this.email = email;
        this.fullName = fullName;
        this.pictureUrl = pictureUrl;
        this.lastLoginAt = Instant.now();
    }

    public void rememberCheckoutDetails(String phone, LocalDate dateOfBirth) {
        this.phone = phone;
        this.dateOfBirth = dateOfBirth;
    }

    public void block(String reason, String by) {
        this.blocked = true;
        this.blockedReason = reason;
        this.blockedBy = by;
        this.blockedAt = Instant.now();
    }

    public void unblock() {
        this.blocked = false;
        this.blockedReason = null;
        this.blockedBy = null;
        this.blockedAt = null;
    }

    public Long getId() { return id; }
    public String getGoogleSub() { return googleSub; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPictureUrl() { return pictureUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public String getPhone() { return phone; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public boolean isBlocked() { return blocked; }
    public String getBlockedReason() { return blockedReason; }
    public Instant getBlockedAt() { return blockedAt; }
    public String getBlockedBy() { return blockedBy; }
}
