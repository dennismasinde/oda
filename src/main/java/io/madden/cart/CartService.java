package io.madden.cart;

import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.spring.annotation.VaadinSessionScope;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * The customer's cart. One per browser session. It only remembers product ids and
 * quantities; prices are always looked up from the database by {@link PricingService}.
 */
@Component
@VaadinSessionScope
public class CartService implements Serializable {

    public static final int MAX_PER_LINE = 20;

    private final Map<Long, Integer> quantities = new LinkedHashMap<>();
    private transient List<IntConsumer> listeners;

    public synchronized void add(long itemId, int qty, int maxAvailable) {
        int limit = Math.max(0, Math.min(MAX_PER_LINE, maxAvailable));
        int next = Math.min(limit, quantities.getOrDefault(itemId, 0) + Math.max(1, qty));
        if (next <= 0) return;
        quantities.put(itemId, next);
        fire();
    }

    public synchronized void setQuantity(long itemId, int qty, int maxAvailable) {
        if (!quantities.containsKey(itemId)) return;
        int limit = Math.max(0, Math.min(MAX_PER_LINE, maxAvailable));
        if (qty <= 0 || limit == 0) quantities.remove(itemId);
        else quantities.put(itemId, Math.min(qty, limit));
        fire();
    }

    public synchronized void remove(long itemId) {
        if (quantities.remove(itemId) != null) fire();
    }

    public synchronized void clear() {
        if (!quantities.isEmpty()) { quantities.clear(); fire(); }
    }

    public synchronized List<CartLine> lines() {
        List<CartLine> out = new ArrayList<>();
        quantities.forEach((id, q) -> out.add(new CartLine(id, q)));
        return out;
    }

    public synchronized int itemCount() {
        return quantities.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Called (possibly from another UI's thread) whenever the item count changes. */
    public synchronized Registration addCountListener(IntConsumer listener) {
        if (listeners == null) listeners = new ArrayList<>();
        listeners.add(listener);
        return () -> { synchronized (CartService.this) { if (listeners != null) listeners.remove(listener); } };
    }

    private void fire() {
        if (listeners == null) return;
        int count = itemCount();
        for (IntConsumer l : new ArrayList<>(listeners)) l.accept(count);
    }
}
