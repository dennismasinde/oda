package io.madden.notify;

import io.madden.auth.AdminAccount;
import io.madden.auth.AdminAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Creates, lists and clears in-app notifications. A person is addressed by "recipient keys": customers by
 * their Google id, staff by their email. The bell subscribes to both, so someone who is a customer and
 * staff sees everything in one place. A notification is saved with the caller's transaction and pushed to
 * open browsers only after that transaction commits, so nobody is told about something that was rolled back.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int KEEP_DAYS = 30;

    private final UserNotificationRepository repo;
    private final AdminAccountRepository admins;
    private final NotificationBroadcaster broadcaster;

    public NotificationService(UserNotificationRepository repo, AdminAccountRepository admins, NotificationBroadcaster broadcaster) {
        this.repo = repo;
        this.admins = admins;
        this.broadcaster = broadcaster;
    }

    public static String customerKey(String googleSub) { return "sub:" + googleSub; }
    public static String staffKey(String email) { return "email:" + email.toLowerCase(Locale.ROOT); }

    @Transactional
    public void notifyKey(String key, UserNotification.Type type, String title, String message, String link) {
        NotificationItem item = NotificationItem.of(repo.save(new UserNotification(key, type, title, message, link)));
        afterCommit(() -> broadcaster.broadcast(key, item));
    }

    /** Everyone enabled who may manage orders (super admins, admins, order managers). */
    @Transactional
    public void notifyOrderStaff(UserNotification.Type type, String title, String message, String link) {
        for (AdminAccount a : admins.findAll()) {
            if (a.isEnabled() && a.getRole().canManageOrders()) notifyKey(staffKey(a.getEmail()), type, title, message, link);
        }
    }

    /** Everyone enabled who may manage the catalogue and stock (super admins, admins, inventory managers). */
    @Transactional
    public void notifyCatalogStaff(UserNotification.Type type, String title, String message, String link) {
        for (AdminAccount a : admins.findAll()) {
            if (a.isEnabled() && a.getRole().canManageCatalog()) notifyKey(staffKey(a.getEmail()), type, title, message, link);
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationItem> recent(Collection<String> keys) {
        return repo.findTop30ByRecipientKeyInOrderByCreatedAtDescIdDesc(keys).stream().map(NotificationItem::of).toList();
    }

    @Transactional(readOnly = true)
    public long unread(Collection<String> keys) { return repo.countByRecipientKeyInAndReadAtIsNull(keys); }

    @Transactional
    public void markAllRead(Collection<String> keys) { repo.markAllRead(keys, Instant.now()); }

    @Transactional
    public void markRead(Long id, Collection<String> keys) { repo.markRead(id, keys, Instant.now()); }

    /** Notifications are short-lived; keep a month. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Africa/Nairobi")
    @Transactional
    public void purgeOld() {
        int n = repo.deleteOlderThan(Instant.now().minus(KEEP_DAYS, ChronoUnit.DAYS));
        if (n > 0) log.info("Purged {} old notification(s)", n);
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }
}
