package io.madden.catalog;

import io.madden.inventory.InventoryService;
import io.madden.inventory.MovementType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** With {@code shop.seed-sample-data=true}, fills an empty catalogue with a few made-up products so the shop is not blank. */
@Component
@Order(1)
@ConditionalOnProperty(name = "shop.seed-sample-data", havingValue = "true")
public class SampleDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataSeeder.class);

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final InventoryService inventory;

    public SampleDataSeeder(ProductRepository products, CategoryRepository categories, InventoryService inventory) {
        this.products = products;
        this.categories = categories;
        this.inventory = inventory;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (products.count() > 0) return;
        add("Golden Lager", "Sample Brewery", "BEER", 500, "4.5", 180, 48, "Crisp and cold, easy drinking.");
        add("Dark Stout", "Sample Brewery", "BEER", 500, "5.2", 220, 24, "Roasted malt, smooth finish.");
        add("Dry Red", "Sample Vineyards", "WINE", 750, "13.5", 1800, 12, "Medium body with soft tannins.");
        add("Crisp White", "Sample Vineyards", "WINE", 750, "12.0", 1700, 10, "Citrus and green apple.");
        add("Blended Whisky", "Sample Distillers", "WHISKY", 750, "40.0", 3200, 8, "Smooth blend, good for gifts.");
        add("London Dry Gin", "Sample Distillers", "SPIRITS", 750, "43.0", 2900, 6, "Juniper-forward and dry.");
        add("Tonic Water", "Sample Mixers", "MIXERS", 500, null, 90, 60, "Classic tonic.");
        log.info("Seeded {} sample products", products.count());
    }

    private void add(String name, String brand, String categoryCode, int ml, String abv, long price, int stock, String desc) {
        Category c = categories.findByCode(categoryCode).orElse(null);
        if (c == null) return;
        Product p = new Product(name, c, price);
        p.update(name, brand, null, c, desc, null, ml, abv == null ? null : new BigDecimal(abv), price, 5, true);
        p = products.save(p);
        inventory.add(p.getId(), stock, MovementType.INITIAL, null, "system", "Sample data");
    }
}
