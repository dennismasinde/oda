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

    /**
     * An order was handed to a rider. The customer hears about it when it first goes out (or goes out again after a
     * failed attempt), not when it is merely moved from one rider to another; the rider is told either way.
     */
    public void dispatched(CustomerOrder o, io.madden.auth.AdminAccount rider, String previousRider, boolean tellCustomer) {
        String n = o.getOrderNumber();
        if (tellCustomer) {
            notifications.notifyKey(customerKey(o.getCustomerSub()), Type.ORDER_ON_THE_WAY, "Your order is on the way",
                    "Order " + n + " is on its way" + (o.getDeliveryArea() == null ? "" : " to " + o.getDeliveryArea())
                            + ". Please keep your phone nearby, our rider will call you, and have your ID ready.", link(o));
        }
        notifications.notifyKey(NotificationService.staffKey(rider.getEmail()), Type.DELIVERY_ASSIGNED, "New delivery: " + n,
                o.getCustomerName() + " · " + o.getDeliveryArea() + " · +" + o.getContactPhone(), "deliveries");
        if (previousRider != null && !previousRider.equalsIgnoreCase(rider.getEmail())) {
            notifications.notifyKey(NotificationService.staffKey(previousRider), Type.DELIVERY_ASSIGNED, "Delivery reassigned",
                    "Order " + n + " was given to someone else. You no longer need to deliver it.", "deliveries");
        }
    }

    /** A rider could not hand the order over: tell the customer, and tell the order staff so they can send it out again. */
    public void deliveryFailed(CustomerOrder o, String riderEmail, String reason) {
        String n = o.getOrderNumber();
        notifications.notifyKey(customerKey(o.getCustomerSub()), Type.DELIVERY_FAILED, "We couldn't deliver your order",
                "We could not complete delivery of order " + n + ". We will contact you to arrange another attempt"
                        + (shop.phone().isBlank() ? "." : ", or call us on " + shop.phone() + "."), link(o));
        notifications.notifyOrderStaff(Type.DELIVERY_FAILED, "Delivery failed: " + n,
                (reason == null ? "No reason given" : reason) + " · reported by " + riderEmail, "admin?section=Orders");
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
            case DELIVERY_FAILED -> { /* announced by deliveryFailed(), which carries the reason */ }
            case NEW -> { /* nothing to announce */ }
        }
    }
}
