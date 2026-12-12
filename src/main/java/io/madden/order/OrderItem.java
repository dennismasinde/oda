package io.madden.order;

import jakarta.persistence.*;

/** Snapshot of an ordered product: name and price as they were at checkout. */
@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private CustomerOrder order;

    @Column(nullable = false)
    private Long itemId;
    @Column(nullable = false)
    private String itemName;
    @Column(nullable = false)
    private long unitPrice;
    @Column(nullable = false)
    private int quantity;

    protected OrderItem() {}

    OrderItem(CustomerOrder order, Long itemId, String itemName, long unitPrice, int quantity) {
        this.order = order;
        this.itemId = itemId;
        this.itemName = itemName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    public Long getItemId() { return itemId; }
    public String getItemName() { return itemName; }
    public long getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
    public long getLineTotal() { return unitPrice * quantity; }
}
