package io.madden.catalog;

import io.madden.auth.AdminAccount;
import io.madden.inventory.InventoryService;
import io.madden.inventory.MovementType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Admin CRUD for products. Always works on a freshly loaded row, so a stale screen can never write an old
 * stock count back (stock only ever changes through {@link InventoryService}).
 */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    /** Everything the product form edits. {@code openingStock} is only used when creating. */
    public record Data(String name, String brand, String sku, Category category, String description, String tags,
                       Integer volumeMl, BigDecimal abv, long price, int lowStockThreshold, boolean active,
                       Integer openingStock) {}

    private final ProductRepository products;
    private final InventoryService inventory;

    public ProductService(ProductRepository products, InventoryService inventory) {
        this.products = products;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public List<Product> all() { return products.findAll(Sort.by("name")); }

    @Transactional(readOnly = true)
    public List<Product> lowStock() { return products.findLowStock(); }

    /** Creates (id == null) or updates a product. {@code newImageUrl} null keeps the current picture. */
    @Transactional
    public Product save(AdminAccount actor, Long id, Data d, String newImageUrl) {
        requireAllowed(actor);
        String name = d.name() == null ? "" : d.name().trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 120) throw new IllegalArgumentException("The product name must be 2 to 120 characters.");
        if (d.category() == null) throw new IllegalArgumentException("Choose a category.");
        if (d.price() <= 0) throw new IllegalArgumentException("Enter a price above zero.");
        if (d.lowStockThreshold() < 0 || d.lowStockThreshold() > 100000) throw new IllegalArgumentException("The low-stock level must be 0 or more.");
        if (d.volumeMl() != null && (d.volumeMl() < 1 || d.volumeMl() > 100000)) throw new IllegalArgumentException("Enter the size in millilitres (1 to 100,000).");
        if (d.abv() != null && (d.abv().signum() < 0 || d.abv().compareTo(new BigDecimal("96")) > 0))
            throw new IllegalArgumentException("Alcohol content must be between 0 and 96%.");
        if (d.openingStock() != null && d.openingStock() < 0) throw new IllegalArgumentException("Opening stock cannot be negative.");
        String brand = blankToNull(d.brand());
        if (brand != null && brand.length() > 80) throw new IllegalArgumentException("Keep the brand under 80 characters.");
        String description = blankToNull(d.description());
        if (description != null && description.length() > 2000) throw new IllegalArgumentException("Keep the description under 2000 characters.");
        String tags = blankToNull(d.tags());
        if (tags != null && tags.length() > 200) throw new IllegalArgumentException("Keep the tags under 200 characters.");
        String sku = blankToNull(d.sku()) == null ? null : d.sku().trim().toUpperCase(Locale.ROOT);
        if (sku != null) {
            if (sku.length() > 64) throw new IllegalArgumentException("Keep the SKU under 64 characters.");
            products.findBySku(sku).filter(o -> id == null || !o.getId().equals(id))
                    .ifPresent(o -> { throw new IllegalArgumentException("SKU " + o.getSku() + " is already used by " + o.getName() + "."); });
        }

        Product p = id == null ? new Product(name, d.category(), d.price())
                               : products.findById(id).orElseThrow(() -> new IllegalArgumentException("That product no longer exists."));
        p.update(name, brand, sku, d.category(), description, tags, d.volumeMl(), d.abv(), d.price(), d.lowStockThreshold(), d.active());
        if (newImageUrl != null) p.setImageUrl(newImageUrl);
        p = products.save(p);
        if (id == null && d.openingStock() != null && d.openingStock() > 0) {
            inventory.add(p.getId(), d.openingStock(), MovementType.INITIAL, null, actor.getEmail(), "Opening stock");
        }
        log.info("PRODUCT SAVED: {} (id={}) price={} by {}", name, p.getId(), d.price(), actor.getEmail());
        return p;
    }

    @Transactional
    public void setActive(AdminAccount actor, Long id, boolean active) {
        requireAllowed(actor);
        find(id).setActive(active);
    }

    /**
     * Deletes a product for good. Past orders and the stock log keep their own copy of the name and price,
     * so history is unaffected. Unpublishing is the gentler option.
     */
    @Transactional
    public void delete(AdminAccount actor, Long id) {
        requireAllowed(actor);
        Product p = find(id);
        String name = p.getName();
        products.deleteById(id);
        log.info("PRODUCT DELETED: {} (id={}) by {}", name, id, actor.getEmail());
    }

    private Product find(Long id) {
        return products.findById(id).orElseThrow(() -> new IllegalArgumentException("That product no longer exists."));
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static void requireAllowed(AdminAccount actor) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageCatalog())
            throw new SecurityException("You are not allowed to manage products.");
    }
}
