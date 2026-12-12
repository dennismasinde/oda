package io.madden.library;

import jakarta.persistence.*;
import java.time.Instant;

/** A product a signed-in customer has saved (hearted). Shared by every device they sign in on. */
@Entity
@Table(name = "saved_products",
        uniqueConstraints = @UniqueConstraint(name = "uk_saved_customer_product", columnNames = {"customer_sub", "product_id"}))
public class SavedProduct {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Google "sub" of the customer (same key the cart and orders use). */
    @Column(name = "customer_sub", nullable = false, length = 64)
    private String customerSub;
    @Column(name = "product_id", nullable = false)
    private long productId;
    @Column(nullable = false)
    private Instant createdAt;

    protected SavedProduct() {}
    public SavedProduct(String customerSub, long productId) {
        this.customerSub = customerSub;
        this.productId = productId;
        this.createdAt = Instant.now();
    }
    public long getProductId() { return productId; }
}
