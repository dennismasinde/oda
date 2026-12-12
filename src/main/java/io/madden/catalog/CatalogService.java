package io.madden.catalog;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Read side of the shop: what customers can browse and search. */
@Service
public class CatalogService {

    public enum SortOption {
        NAME("Name A-Z", Sort.by("name")),
        PRICE_LOW("Price: low to high", Sort.by("price")),
        PRICE_HIGH("Price: high to low", Sort.by(Sort.Direction.DESC, "price")),
        NEWEST("Newest", Sort.by(Sort.Direction.DESC, "id"));

        private final String label;
        private final Sort sort;
        SortOption(String label, Sort sort) { this.label = label; this.sort = sort; }
        public String label() { return label; }
        Sort sort() { return sort; }
    }

    private final ProductRepository products;

    public CatalogService(ProductRepository products) { this.products = products; }

    /** Published products (sold-out ones included, shown as such), filtered by search text and category. */
    @Transactional(readOnly = true)
    public List<Product> browse(String query, Category category, SortOption sort) {
        Sort s = (sort == null ? SortOption.NAME : sort).sort();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "");
        if (q.isEmpty()) {
            return category == null ? products.findByActiveTrue(s) : products.findByActiveTrueAndCategory(category, s);
        }
        return category == null ? products.search(q, s) : products.searchInCategory(q, category, s);
    }
}
