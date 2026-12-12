package io.madden.order;

import java.util.List;

/** Where a PAID order is in fulfilment. Payment is tracked separately by {@link OrderStatus}. */
public enum FulfilmentStatus {
    NEW, PACKING, READY, ON_THE_WAY, COMPLETED;

    /** The next step for this kind of order, or null when it is already complete. Pickup orders skip ON_THE_WAY. */
    public FulfilmentStatus next(FulfilmentType type) {
        return switch (this) {
            case NEW -> PACKING;
            case PACKING -> READY;
            case READY -> type == FulfilmentType.DELIVERY ? ON_THE_WAY : COMPLETED;
            case ON_THE_WAY -> COMPLETED;
            case COMPLETED -> null;
        };
    }

    /** Handing alcohol to a customer is the moment ID must be checked, for delivery and pickup alike. */
    public boolean handoverNeedsIdCheck(FulfilmentType type) {
        return next(type) == COMPLETED;
    }

    /** What the customer and the staff call this step. */
    public String label(FulfilmentType type) {
        return switch (this) {
            case NEW -> "Order received";
            case PACKING -> "Being packed";
            case READY -> type == FulfilmentType.PICKUP ? "Ready for pickup" : "Packed";
            case ON_THE_WAY -> "On the way";
            case COMPLETED -> type == FulfilmentType.PICKUP ? "Collected" : "Delivered";
        };
    }

    /** Text for the button that moves an order out of this step. */
    public String actionLabel(FulfilmentType type) {
        return switch (this) {
            case NEW -> "Start packing";
            case PACKING -> "Mark packed";
            case READY -> type == FulfilmentType.DELIVERY ? "Out for delivery" : "Hand over";
            case ON_THE_WAY -> "Mark delivered";
            case COMPLETED -> "";
        };
    }

    /** The steps a customer sees for this kind of order, in order. */
    public static List<FulfilmentStatus> steps(FulfilmentType type) {
        return type == FulfilmentType.DELIVERY
                ? List.of(NEW, PACKING, READY, ON_THE_WAY, COMPLETED)
                : List.of(NEW, PACKING, READY, COMPLETED);
    }
}
