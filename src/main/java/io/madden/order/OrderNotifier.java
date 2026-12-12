package io.madden.order;

import io.madden.ShopConfig;
import io.madden.notify.NotificationService;
import io.madden.notify.UserNotification.Type;
import org.springframework.stereotype.Component;

import static io.madden.notify.NotificationService.customerKey;

/** Turns order events into the notifications customers and staff see in the bell. */
@Component
public class OrderNotifier {

    private final NotificationService notifications;
    private final ShopConfig shop;

    public OrderNotifier(NotificationService notifications, ShopConfig shop) {
        this.notifications = notifications;
        this.shop = shop;
    }

    private static String link(CustomerOrder o) { return "order/" + o.getOrderNumber(); }

    /** Payment confirmed: tell the customer, and tell staff there is a new paid order. */
    public void paymentReceived(CustomerOrder o) {
        String n = o.getOrderNumber();
        notifications.notifyKey(customerKey(o.getCustomerSub()), Type.PAYMENT_RECEIVED, "Payment received",
                "We received " + shop.money(o.getTotal()) + " for order " + n + ". We are getting it ready.", link(o));
        notifications.notifyOrderStaff(Type.NEW_ORDER, "New paid order " + n,
                o.getFulfilmentType().label() + " · " + o.getCustomerName() + " · " + shop.money(o.getTotal()),
                "admin?section=Orders");
    }

    public void paymentFailed(CustomerOrder o) {
        notifications.notifyKey(customerKey(o.getCustomerSub()), Type.PAYMENT_FAILED, "Payment not completed",
                "Your payment for order " + o.getOrderNumber() + " didn't go through. Open the order to try again.", link(o));
    }

    public void cancelled(CustomerOrder o) {
        notifications.notifyKey(customerKey(o.getCustomerSub()), Type.ORDER_CANCELLED, "Order cancelled",
                "Order " + o.getOrderNumber() + " was cancelled. If you were charged, please contact us"
                        + (shop.phone().isBlank() ? "." : " on " + shop.phone() + "."), link(o));
    }

    /** Staff moved a paid order forward. NEW is the starting point and is never announced. */
    public void progress(CustomerOrder o, FulfilmentStatus now) {
        String n = o.getOrderNumber();
        boolean delivery = o.getFulfilmentType() == FulfilmentType.DELIVERY;
        String key = customerKey(o.getCustomerSub());
        switch (now) {
            case PACKING -> notifications.notifyKey(key, Type.ORDER_PACKING, "Packing your order",
                    "We have started packing order " + n + ".", link(o));
            case READY -> notifications.notifyKey(key, Type.ORDER_READY,
                    delivery ? "Order packed" : "Ready for pickup",
                    delivery ? "Order " + n + " is packed and waiting for the rider. Please have your ID ready."
                             : "Order " + n + " is ready and waiting for you" + (shop.address().isBlank() ? "." : " at " + shop.address() + "."),
                    link(o));
            case ON_THE_WAY -> notifications.notifyKey(key, Type.ORDER_ON_THE_WAY, "Your order is on the way",
                    "Order " + n + " has been dispatched" + (o.getDeliveryArea() == null ? "." : " to " + o.getDeliveryArea() + "."), link(o));
            case COMPLETED -> notifications.notifyKey(key, Type.ORDER_COMPLETED,
                    delivery ? "Delivered. Enjoy responsibly!" : "Collected. Enjoy responsibly!",
                    "Order " + n + " is complete. Thank you for choosing " + shop.name() + ".", link(o));
            case NEW -> { /* nothing to announce */ }
        }
    }
}
