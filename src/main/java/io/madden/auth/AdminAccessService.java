package io.madden.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Administrator accounts. Every change needs an enabled SUPER_ADMIN (checked here, not only in the UI),
 * and the rules that stop the shop locking itself out live here too.
 */
@Service
public class AdminAccessService {

    private static final Logger log = LoggerFactory.getLogger(AdminAccessService.class);

    private final AdminAccountRepository admins;
    private final Set<String> configuredEmails;

    public AdminAccessService(AdminAccountRepository admins, @Value("${shop.admin.emails:}") String configured) {
        this.admins = admins;
        this.configuredEmails = Arrays.stream(configured.split(",")).map(AdminAccount::normalize)
                .filter(e -> !e.isBlank()).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public Optional<AdminAccount> findEnabled(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        return admins.findByEmailIgnoreCase(AdminAccount.normalize(email)).filter(AdminAccount::isEnabled);
    }

    @Transactional
    public void recordLogin(String email) {
        findEnabled(email).ifPresent(AdminAccount::recordLogin);
    }

    @Transactional
    public AdminAccount invite(AdminAccount actor, String email, AdminRole role) {
        requireSuperAdmin(actor);
        String normalized = AdminAccount.normalize(email);
        if (normalized.isBlank() || !normalized.contains("@")) throw new IllegalArgumentException("Enter a valid email address.");
        if (role == null) throw new IllegalArgumentException("Choose a role.");
        if (admins.findByEmailIgnoreCase(normalized).isPresent()) throw new IllegalArgumentException("That email already has an administrator account.");
        log.info("ADMIN ADDED: {} as {} by {}", normalized, role, actor.getEmail());
        return admins.save(new AdminAccount(normalized, role));
    }

    @Transactional
    public void changeRole(AdminAccount actor, Long id, AdminRole newRole) {
        requireSuperAdmin(actor);
        if (newRole == null) throw new IllegalArgumentException("Choose a role.");
        AdminAccount target = find(id);
        if (target.getId().equals(actor.getId())) throw new IllegalArgumentException("You cannot change your own role.");
        if (target.getRole() == newRole) return;
        if (target.getRole() == AdminRole.SUPER_ADMIN) requireAnotherSuperAdmin(target);
        log.info("ADMIN ROLE CHANGED: {} {} -> {} by {}", target.getEmail(), target.getRole(), newRole, actor.getEmail());
        target.setRole(newRole);
    }

    @Transactional
    public void setEnabled(AdminAccount actor, Long id, boolean enabled) {
        requireSuperAdmin(actor);
        AdminAccount target = find(id);
        if (target.getId().equals(actor.getId())) throw new IllegalArgumentException("You cannot disable your own account.");
        if (!enabled && target.getRole() == AdminRole.SUPER_ADMIN) requireAnotherSuperAdmin(target);
        log.info("ADMIN {}: {} by {}", enabled ? "ENABLED" : "DISABLED", target.getEmail(), actor.getEmail());
        target.setEnabled(enabled);
    }

    /** Permanently removes an administrator account. They lose access on their next click. */
    @Transactional
    public void delete(AdminAccount actor, Long id) {
        requireSuperAdmin(actor);
        AdminAccount target = find(id);
        if (target.getId().equals(actor.getId())) throw new IllegalArgumentException("You cannot delete your own account.");
        if (configuredEmails.contains(target.getEmail()))
            throw new IllegalStateException(target.getEmail() + " is listed in SHOP_ADMIN_EMAILS and would be re-created on the next restart. "
                    + "Remove it from that setting first, or disable the account instead.");
        if (target.getRole() == AdminRole.SUPER_ADMIN && target.isEnabled()) requireAnotherSuperAdmin(target);
        log.info("ADMIN DELETED: {} ({}) by {}", target.getEmail(), target.getRole(), actor.getEmail());
        admins.delete(target);
    }

    private AdminAccount find(Long id) {
        return admins.findById(id).orElseThrow(() -> new IllegalArgumentException("That administrator no longer exists."));
    }

    private void requireAnotherSuperAdmin(AdminAccount target) {
        if (admins.countByRoleAndEnabledTrueAndIdNot(AdminRole.SUPER_ADMIN, target.getId()) == 0)
            throw new IllegalStateException("There must always be at least one other enabled super administrator.");
    }

    private static void requireSuperAdmin(AdminAccount actor) {
        if (actor == null || !actor.isEnabled() || actor.getRole() != AdminRole.SUPER_ADMIN)
            throw new SecurityException("Only a super administrator can manage administrators.");
    }
}
