package io.madden.inventory;

import io.madden.catalog.Product;
import io.madden.catalog.ProductRepository;
import io.madden.notify.NotificationService;
import io.madden.notify.UserNotification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The only place stock counts change. Every change is an atomic database update (two buyers can never
 * both take the last bottle) written to the ledger in the same transaction. Methods join the caller's
 * transaction, so a failed order rolls its movements back too. Inventory staff are told once, when an
 * item first drops to its reorder level.
 */
@Service
public class InventoryService {

    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final NotificationService notifications;

    public InventoryService(ProductRepository products, StockMovementRepository movements, NotificationService notifications) {
        this.products = products;
        this.movements = movements;
        this.notifications = notifications;
    }

    /** Takes stock if enough is left. Returns false (changing nothing) when short. */
    @Transactional
    public boolean tryRemove(Long productId, int qty, MovementType type, String reference, String actor) {
        return tryRemove(productId, qty, type, reference, actor, null);
    }

    @Transactional
    public boolean tryRemove(Long productId, int qty, MovementType type, String reference, String actor, String note) {
        requirePositive(qty);
        if (products.removeIfAvailable(productId, qty) == 0) {
            if (products.stockOf(productId) == null) throw new IllegalArgumentException("Unknown product " + productId);
            return false;
        }
        record(productId, -qty, type, reference, actor, note);
        warnIfLow(productId, qty);
        return true;
    }

    /** Takes stock even if the count goes negative (money already received for bottles we no longer have). */
    @Transactional
    public void forceRemove(Long productId, int qty, MovementType type, String reference, String actor) {
        requirePositive(qty);
        if (products.stockOf(productId) == null) throw new IllegalArgumentException("Unknown product " + productId);
        products.adjustStock(productId, -qty);
        record(productId, -qty, type, reference, actor, null);
        warnIfLow(productId, qty);
    }

    /** Adds stock (a delivery from the supplier, releasing a reservation). */
    @Transactional
    public void add(Long productId, int qty, MovementType type, String reference, String actor, String note) {
        requirePositive(qty);
        if (products.stockOf(productId) == null) throw new IllegalArgumentException("Unknown product " + productId);
        products.adjustStock(productId, qty);
        record(productId, qty, type, reference, actor, note);
    }

    /** Removes stock for breakage, theft or expiry. Logged with the reason. */
    @Transactional
    public void writeOff(Long productId, int qty, String actor, String note) {
        requirePositive(qty);
        if (note == null || note.isBlank()) throw new IllegalArgumentException("Say why the stock is being written off.");
        if (!tryRemove(productId, qty, MovementType.WRITE_OFF, null, actor, note.trim()))
            throw new IllegalArgumentException("There are fewer than " + qty + " in stock.");
    }

    /** Sets the stock to a counted value, logging the difference. */
    @Transactional
    public void setOnHand(Long productId, int counted, String actor, String note) {
        if (counted < 0) throw new IllegalArgumentException("Stock cannot be negative.");
        Product p = products.lockById(productId).orElseThrow(() -> new IllegalArgumentException("Unknown product " + productId));
        int delta = counted - p.getStock();
        if (delta == 0) return;
        p.setStock(counted);
        products.saveAndFlush(p);
        movements.save(new StockMovement(productId, p.getName(), MovementType.ADJUSTMENT, delta, counted, null, actor, note));
    }

    @Transactional(readOnly = true)
    public List<StockMovement> recent() { return movements.findTop300ByOrderByCreatedAtDescIdDesc(); }

    private void record(Long productId, int delta, MovementType type, String reference, String actor, String note) {
        Integer balance = products.stockOf(productId);
        String name = products.nameOf(productId);
        movements.save(new StockMovement(productId, name == null ? "#" + productId : name, type, delta,
                balance == null ? 0 : balance, reference, actor, note));
    }

    /** Notifies inventory staff when this removal is the one that crossed the reorder level. */
    private void warnIfLow(Long productId, int removed) {
        Integer after = products.stockOf(productId);
        Integer threshold = products.thresholdOf(productId);
        if (after == null || threshold == null) return;
        int before = after + removed;
        if (before > threshold && after <= threshold) {
            String name = products.nameOf(productId);
            notifications.notifyCatalogStaff(UserNotification.Type.LOW_STOCK,
                    after <= 0 ? "Sold out: " + name : "Low stock: " + name,
                    after <= 0 ? name + " has run out." : "Only " + after + " of " + name + " left (reorder level " + threshold + ").",
                    "admin?section=Stock");
        }
    }

    private static void requirePositive(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be at least 1.");
    }
}
