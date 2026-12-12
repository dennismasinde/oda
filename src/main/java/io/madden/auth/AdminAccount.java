package io.madden.auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "admin_accounts", uniqueConstraints = @UniqueConstraint(name = "uk_admin_email", columnNames = "email"))
public class AdminAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true, length = 320) private String email;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private AdminRole role;
    @Column(nullable = false) private boolean enabled = true;
    @Column(nullable = false, updatable = false) private Instant createdAt = Instant.now();
    private Instant lastLoginAt;
    protected AdminAccount() {}
    public AdminAccount(String email, AdminRole role) { this.email = normalize(email); this.role = role; this.enabled = true; }
    public static String normalize(String email) { return email == null ? "" : email.trim().toLowerCase(Locale.ROOT); }
    public void recordLogin() { lastLoginAt = Instant.now(); }
    public Long getId() { return id; }
    public String getEmail() { return email; }
    public AdminRole getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setRole(AdminRole role) { this.role = role; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
