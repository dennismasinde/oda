package io.madden.catalog;

import jakarta.persistence.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/**
 * One sellable bottle, can or pack. Each size is its own product (a 750 ml and a 1 L of the same brand are
 * two rows), which keeps stock, price and the cart simple. {@code stock} only ever changes through
 * {@link io.madden.inventory.InventoryService}, so every change is atomic and lands in the ledger.
 */
@Entity
@Table(name = "products", uniqueConstraints = @UniqueConstraint(name = "uk_product_sku", columnNames = "sku"),
        indexes = @Index(columnList = "name"))
public class Product implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;
    @Column(length = 80)
    private String brand;
    /** Optional stock-keeping code or barcode, stored upper-case. */
    @Column(length = 64)
    private String sku;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    private Category category;

    @Column(length = 2000)
    private String description;
    /** Comma separated, e.g. "Smooth, Gift idea". */
    @Column(length = 200)
    private String tags;

    /** Pack size in millilitres (750 for a bottle of wine). */
    private Integer volumeMl;
    /** Alcohol by volume, in percent (e.g. 40.0). */
    @Column(precision = 4, scale = 1)
    private BigDecimal abv;

    /** Whole shillings. */
    @Column(nullable = false)
    private long price;

    @Column(length = 255)
    private String imageUrl;

    @Column(nullable = false)
    private boolean active = true;

    /** Units on the shelf. May go below zero only when a payment arrives for stock that is already gone. */
    @Column(nullable = false)
    private int stock;
    @Column(nullable = false)
    private int lowStockThreshold = 5;

    protected Product() {}

    public Product(String name, Category category, long price) {
        this.name = name;
        this.category = category;
        this.price = price;
    }

    public void update(String name, String brand, String sku, Category category, String description, String tags,
                       Integer volumeMl, BigDecimal abv, long price, int lowStockThreshold, boolean active) {
        this.name = name;
        this.brand = brand;
        this.sku = sku;
        this.category = category;
        this.description = description;
        this.tags = tags;
        this.volumeMl = volumeMl;
        this.abv = abv;
        this.price = price;
        this.lowStockThreshold = lowStockThreshold;
        this.active = active;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getBrand() { return brand; }
    public String getSku() { return sku; }
    public Category getCategory() { return category; }
    public String getDescription() { return description; }
    public String getTags() { return tags; }
    public Integer getVolumeMl() { return volumeMl; }
    public BigDecimal getAbv() { return abv; }
    public long getPrice() { return price; }
    public String getImageUrl() { return imageUrl; }
    public boolean isActive() { return active; }
    public int getStock() { return stock; }
    public int getLowStockThreshold() { return lowStockThreshold; }

    public void setActive(boolean active) { this.active = active; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    /** For {@link io.madden.inventory.InventoryService} only. */
    public void setStock(int stock) { this.stock = stock; }

    public boolean soldOutNow() { return stock <= 0; }
    public boolean lowStock() { return stock <= lowStockThreshold; }
    /** How many a customer may put in the cart right now. */
    public int maxOrderable() { return Math.max(0, stock); }

    public String imageSrc() { return imageUrl != null && !imageUrl.isBlank() ? imageUrl : category.placeholderImage(); }

    public List<String> tagList() {
        if (tags == null || tags.isBlank()) return List.of();
        return Arrays.stream(tags.split(",")).map(String::trim).filter(t -> !t.isEmpty()).toList();
    }

    /** "750 ml", "1.5 L" or empty. */
    public String sizeLabel() {
        if (volumeMl == null || volumeMl <= 0) return "";
        if (volumeMl >= 1000) {
            return BigDecimal.valueOf(volumeMl).movePointLeft(3).stripTrailingZeros().toPlainString() + " L";
        }
        return volumeMl + " ml";
    }

    /** "40% ABV" or empty. */
    public String abvLabel() {
        if (abv == null) return "";
        return abv.stripTrailingZeros().toPlainString() + "% ABV";
    }

    /** "Brand · 750 ml · 40% ABV", skipping what is missing. */
    public String specLine() {
        return java.util.stream.Stream.of(brand == null ? "" : brand, sizeLabel(), abvLabel())
                .filter(s -> !s.isBlank()).collect(java.util.stream.Collectors.joining(" · "));
    }
}
