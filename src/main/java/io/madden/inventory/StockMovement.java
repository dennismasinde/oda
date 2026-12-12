package io.madden.inventory;

import jakarta.persistence.*;

import java.time.Instant;

/** One immutable row per stock change: who, why, how much, and the balance afterwards. */
@Entity
@Table(name = "stock_movements", indexes = {
        @Index(columnList = "item_id"),
        @Index(columnList = "created_at")})
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_id", nullable = false, updatable = false)
    private Long itemId;
    @Column(nullable = false, updatable = false)
    private String itemName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24)
    private MovementType type;

    @Column(nullable = false, updatable = false)
    private int delta;
    @Column(nullable = false, updatable = false)
    private int balanceAfter;

    /** Order number or receipt number, when there is one. */
    @Column(length = 64, updatable = false)
    private String reference;
    @Column(length = 320, updatable = false)
    private String actor;
    @Column(length = 255, updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected StockMovement() {}

    StockMovement(Long itemId, String itemName, MovementType type, int delta, int balanceAfter,
                  String reference, String actor, String note) {
        this.itemId = itemId;
        this.itemName = itemName;
        this.type = type;
        this.delta = delta;
        this.balanceAfter = balanceAfter;
        this.reference = reference;
        this.actor = actor;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getItemId() { return itemId; }
    public String getItemName() { return itemName; }
    public MovementType getType() { return type; }
    public int getDelta() { return delta; }
    public int getBalanceAfter() { return balanceAfter; }
    public String getReference() { return reference; }
    public String getActor() { return actor; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
