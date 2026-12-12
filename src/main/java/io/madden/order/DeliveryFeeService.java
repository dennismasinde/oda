package io.madden.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Delivery pricing: a flat fee, free above a threshold, optional minimum order. Pickup is always free. */
@Service
public class DeliveryFeeService {

    private final long fee;
    private final long freeOver;
    private final long minimumOrder;

    public DeliveryFeeService(@Value("${shop.delivery.fee:150}") long fee,
                              @Value("${shop.delivery.free-over:0}") long freeOver,
                              @Value("${shop.delivery.minimum-order:0}") long minimumOrder) {
        this.fee = fee;
        this.freeOver = freeOver;
        this.minimumOrder = minimumOrder;
    }

    public long feeFor(FulfilmentType type, long subtotal) {
        if (type != FulfilmentType.DELIVERY) return 0;
        if (freeOver > 0 && subtotal >= freeOver) return 0;
        return fee;
    }

    public long minimumOrder() { return minimumOrder; }
    /** 0 means free delivery is not offered. */
    public long freeOver() { return freeOver; }

    /** Throws with a customer-friendly message when a delivery order is below the minimum. */
    public void requireMinimum(long subtotal) {
        if (minimumOrder > 0 && subtotal < minimumOrder)
            throw new IllegalArgumentException("The minimum order for delivery is KES " + String.format("%,d", minimumOrder) + ". Add a little more, or choose pickup.");
    }
}
