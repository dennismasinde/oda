package io.madden.notify;

import java.time.Instant;

/** A plain snapshot of a notification, safe to hand to the UI and to other threads. */
public record NotificationItem(Long id, UserNotification.Type type, String title, String message,
                               String link, Instant createdAt, boolean read) {

    static NotificationItem of(UserNotification n) {
        return new NotificationItem(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getLink(),
                n.getCreatedAt(), n.getReadAt() != null);
    }

    /** True for notifications that are bad news (shown in red). */
    public boolean negative() {
        return type == UserNotification.Type.PAYMENT_FAILED || type == UserNotification.Type.ORDER_CANCELLED
                || type == UserNotification.Type.DELIVERY_FAILED;
    }
}
