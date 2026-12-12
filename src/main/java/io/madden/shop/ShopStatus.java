package io.madden.shop;

import jakarta.persistence.*;

import java.time.Instant;

/** The single row that says whether the shop is taking online orders right now. */
@Entity
@Table(name = "shop_status")
public class ShopStatus {

    public static final long ROW_ID = 1L;

    @Id
    private Long id = ROW_ID;

    @Column(nullable = false)
    private boolean acceptingOrders = true;

    /** Shown to customers while orders are paused, e.g. "Back at 11:00". */
    @Column(length = 300)
    private String notice;

    private Instant updatedAt = Instant.now();
    @Column(length = 320)
    private String updatedBy;

    protected ShopStatus() {}

    public static ShopStatus open() { return new ShopStatus(); }

    public void set(boolean acceptingOrders, String notice, String by) {
        this.acceptingOrders = acceptingOrders;
        this.notice = notice;
        this.updatedBy = by;
        this.updatedAt = Instant.now();
    }

    public boolean isAcceptingOrders() { return acceptingOrders; }
    public String getNotice() { return notice; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
}
