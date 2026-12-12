package io.madden.library;

import io.madden.catalog.Product;
import io.madden.catalog.ProductRepository;
import io.madden.order.CustomerOrder;
import io.madden.order.OrderItem;
import io.madden.order.OrderRepository;
import io.madden.order.OrderStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A customer's saved drinks and the drinks they have ordered before ("order again"). Signed-in customers only. */
@Service
public class LibraryService {

    /** How many past drinks the History page lists. */
    static final int HISTORY_LIMIT = 24;

    private final SavedProductRepository saved;
    private final ProductRepository products;
    private final OrderRepository orders;

    public LibraryService(SavedProductRepository saved, ProductRepository products, OrderRepository orders) {
        this.saved = saved;
        this.products = products;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public Set<Long> savedIds(String sub) {
        Set<Long> ids = new HashSet<>();
        saved.findByCustomerSubOrderByIdDesc(sub).forEach(s -> ids.add(s.getProductId()));
        return ids;
    }

    /** Saves the product if it isn't saved, otherwise removes it. Returns true when it is saved afterwards. */
    @Transactional
    public boolean toggleSaved(String sub, long productId) {
        if (saved.existsByCustomerSubAndProductId(sub, productId)) {
            saved.deleteByCustomerSubAndProductId(sub, productId);
            return false;
        }
        saved.save(new SavedProduct(sub, productId));
        return true;
    }

    /** Saved products, newest first. Products that were switched off or deleted are left out. */
    @Transactional(readOnly = true)
    public List<Product> saved(String sub) {
        return activeInOrder(saved.findByCustomerSubOrderByIdDesc(sub).stream().map(SavedProduct::getProductId).toList());
    }

    /** Products from this customer's paid orders, most recently ordered first, each listed once. */
    @Transactional(readOnly = true)
    public List<Product> orderedBefore(String sub) {
        Set<Long> ids = new LinkedHashSet<>();
        for (CustomerOrder o : orders.findByCustomerSubOrderByCreatedAtDesc(sub)) {
            if (o.getStatus() != OrderStatus.PAID) continue;
            for (OrderItem i : o.getItems()) {
                if (i.getItemId() != null) ids.add(i.getItemId());
                if (ids.size() >= HISTORY_LIMIT) break;
            }
            if (ids.size() >= HISTORY_LIMIT) break;
        }
        return activeInOrder(new ArrayList<>(ids));
    }

    private List<Product> activeInOrder(List<Long> ids) {
        Map<Long, Product> byId = new HashMap<>();
        for (Product p : products.findAllById(ids)) if (p.isActive()) byId.put(p.getId(), p);
        List<Product> out = new ArrayList<>();
        for (Long id : ids) { Product p = byId.get(id); if (p != null) out.add(p); }
        return out;
    }
}
