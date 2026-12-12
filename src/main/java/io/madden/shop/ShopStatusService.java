package io.madden.shop;

import io.madden.auth.AdminAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Whether online ordering is open: the owner's manual switch AND the daily trading hours must both allow it.
 */
@Service
public class ShopStatusService {

    private static final Logger log = LoggerFactory.getLogger(ShopStatusService.class);

    /**
     * A plain snapshot, so callers never hold a managed entity. {@code acceptingOrders} is the final answer;
     * {@code manuallyOpen} and {@code withinHours} are its two ingredients.
     */
    public record Status(boolean acceptingOrders, boolean manuallyOpen, boolean withinHours, String notice, String hours) {
        public String message() {
            if (!manuallyOpen) {
                return notice == null || notice.isBlank() ? "We are not taking online orders right now. Please check back soon." : notice;
            }
            if (!withinHours) return "We're closed for orders right now. Online orders are open " + hours + " (Nairobi time).";
            return "";
        }
    }

    private final ShopStatusRepository repo;
    private final TradingHours tradingHours;

    public ShopStatusService(ShopStatusRepository repo, TradingHours tradingHours) {
        this.repo = repo;
        this.tradingHours = tradingHours;
    }

    @Transactional
    public Status current() {
        ShopStatus s = repo.findById(ShopStatus.ROW_ID).orElseGet(() -> repo.save(ShopStatus.open()));
        boolean within = tradingHours.isOpenNow();
        return new Status(s.isAcceptingOrders() && within, s.isAcceptingOrders(), within, s.getNotice(), tradingHours.describe());
    }

    public boolean isAcceptingOrders() { return current().acceptingOrders(); }

    @Transactional
    public void update(AdminAccount actor, boolean accepting, String notice) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageOrders())
            throw new SecurityException("You are not allowed to pause or resume orders.");
        String n = notice == null || notice.isBlank() ? null : notice.trim();
        if (n != null && n.length() > 300) throw new IllegalArgumentException("Keep the notice under 300 characters.");
        ShopStatus s = repo.findById(ShopStatus.ROW_ID).orElseGet(() -> repo.save(ShopStatus.open()));
        s.set(accepting, n, actor.getEmail());
        log.info("ORDERING {} by {}", accepting ? "RESUMED" : "PAUSED", actor.getEmail());
    }
}
