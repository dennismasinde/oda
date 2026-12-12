package io.madden.catalog;

import io.madden.auth.AdminAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Category management. Changes need an enabled admin who may manage the catalogue (checked here, not only in the UI). */
@Service
public class CategoryService {

    private static final Logger log = LoggerFactory.getLogger(CategoryService.class);
    private static final String[][] DEFAULTS = {
            {"BEER", "Beer & Cider"}, {"WINE", "Wine"}, {"WHISKY", "Whisky"},
            {"SPIRITS", "Vodka, Gin & Rum"}, {"LIQUEURS", "Liqueurs"}, {"MIXERS", "Mixers & Soft Drinks"}};

    private final CategoryRepository categories;
    private final ProductRepository items;

    public CategoryService(CategoryRepository categories, ProductRepository items) {
        this.categories = categories;
        this.items = items;
    }

    @Transactional(readOnly = true)
    public List<Category> all() { return categories.findAllByOrderBySortOrderAscNameAsc(); }

    @Transactional(readOnly = true)
    public Map<Long, Long> itemCounts() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : items.countsByCategory()) counts.put((Long) row[0], (Long) row[1]);
        return counts;
    }

    /** Starter categories for an empty database. Existing products already point at these codes. */
    @Transactional
    public void ensureDefaults() {
        if (categories.count() > 0) return;
        int order = 1;
        for (String[] d : DEFAULTS) categories.save(new Category(d[0], d[1], order++));
        log.info("Created {} starter categories", DEFAULTS.length);
    }

    @Transactional
    public Category create(AdminAccount actor, String name) {
        requireAllowed(actor);
        String clean = cleanName(name);
        if (categories.existsByNameIgnoreCase(clean)) throw new IllegalArgumentException("A category called \"" + clean + "\" already exists.");
        int next = categories.findAll().stream().mapToInt(Category::getSortOrder).max().orElse(0) + 1;
        Category c = categories.save(new Category(uniqueCode(clean), clean, next));
        log.info("CATEGORY CREATED: {} ({}) by {}", c.getName(), c.getCode(), actor.getEmail());
        return c;
    }

    @Transactional
    public Category rename(AdminAccount actor, Long id, String name) {
        requireAllowed(actor);
        String clean = cleanName(name);
        Category c = categories.findById(id).orElseThrow(() -> new IllegalArgumentException("Category not found."));
        categories.findByNameIgnoreCase(clean).filter(o -> !o.getId().equals(id))
                .ifPresent(o -> { throw new IllegalArgumentException("A category called \"" + clean + "\" already exists."); });
        String old = c.getName();
        c.setName(clean);
        log.info("CATEGORY RENAMED: {} -> {} by {}", old, clean, actor.getEmail());
        return c;
    }

    /** Moves a category one place up (direction -1) or down (+1) in the shop tab order. */
    @Transactional
    public void move(AdminAccount actor, Long id, int direction) {
        requireAllowed(actor);
        List<Category> list = categories.findAllByOrderBySortOrderAscNameAsc();
        for (int i = 0; i < list.size(); i++) list.get(i).setSortOrder(i + 1);   // normalise, so swaps are always clean
        int idx = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).getId().equals(id)) idx = i;
        if (idx < 0) throw new IllegalArgumentException("Category not found.");
        int other = idx + (direction < 0 ? -1 : 1);
        if (other < 0 || other >= list.size()) return;
        int a = list.get(idx).getSortOrder();
        list.get(idx).setSortOrder(list.get(other).getSortOrder());
        list.get(other).setSortOrder(a);
    }

    /**
     * Deletes a category. If products still use it they must be moved to another category first
     * (pass {@code moveItemsTo}); otherwise the delete is refused.
     */
    @Transactional
    public void delete(AdminAccount actor, Long id, Long moveItemsTo) {
        requireAllowed(actor);
        Category c = categories.findById(id).orElseThrow(() -> new IllegalArgumentException("Category not found."));
        long used = items.countByCategory(c);
        if (used > 0) {
            if (moveItemsTo == null)
                throw new IllegalStateException(used + " product(s) use \"" + c.getName() + "\". Choose a category to move them to.");
            if (moveItemsTo.equals(id)) throw new IllegalArgumentException("Choose a different category to move the products to.");
            Category target = categories.findById(moveItemsTo).orElseThrow(() -> new IllegalArgumentException("Target category not found."));
            items.reassignCategory(c, target);
            log.info("CATEGORY PRODUCTS MOVED: {} product(s) from {} to {} by {}", used, c.getName(), target.getName(), actor.getEmail());
        }
        categories.delete(c);
        log.info("CATEGORY DELETED: {} ({}) by {}", c.getName(), c.getCode(), actor.getEmail());
    }

    private static void requireAllowed(AdminAccount actor) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageCatalog())
            throw new SecurityException("You are not allowed to manage categories.");
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (n.length() < 2 || n.length() > 64) throw new IllegalArgumentException("Category names must be 2 to 64 characters.");
        return n;
    }

    private String uniqueCode(String name) {
        String base = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.isBlank()) base = "CATEGORY";
        if (base.length() > 26) base = base.substring(0, 26);
        String code = base;
        for (int i = 2; categories.existsByCode(code); i++) code = base + "_" + i;
        return code;
    }
}
