package io.madden.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.shared.Registration;
import io.madden.ShopConfig;
import io.madden.auth.AuthService;
import io.madden.auth.ShopUser;
import io.madden.cart.CartService;
import io.madden.order.CustomerOrder;
import io.madden.order.FulfilmentType;
import io.madden.order.FulfilmentStatus;
import io.madden.order.OrderItem;
import io.madden.order.OrderService;
import io.madden.order.OrderStatus;
import io.madden.payment.PaymentService;
import io.madden.payment.PaymentService.AttemptState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Pesapal's callback lands here. The page asks the server to verify the payment with Pesapal (never
 * trusting the URL), polls while the payment is in flight, and once paid shows live fulfilment progress.
 */
@Route(value = "order", layout = MainLayout.class)
@PageTitle("Your order")
public class OrderConfirmationView extends Div implements HasUrlParameter<String> {

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmationView.class);
    private static final int PAYMENT_POLL_MS = 4000;
    private static final int MAX_PAYMENT_POLLS = 30;   // ~2 minutes
    private static final int TRACK_POLL_MS = 10000;
    private static final int MAX_TRACK_POLLS = 360;    // ~1 hour

    private final AuthService auth;
    private final OrderService orders;
    private final PaymentService payments;
    private final CartService cart;
    private final ShopConfig shop;

    private ShopUser user;
    private String orderNumber;
    private boolean fromPesapal;
    private boolean polling;        // the current render wants the page to keep refreshing
    private int pollMs = PAYMENT_POLL_MS;
    private int polls;
    private UI pollUi;
    private Registration pollRegistration;

    public OrderConfirmationView(AuthService auth, OrderService orders, PaymentService payments,
                                 CartService cart, ShopConfig shop) {
        this.auth = auth;
        this.orders = orders;
        this.payments = payments;
        this.cart = cart;
        this.shop = shop;
        addClassName("page");
    }

    @Override
    public void setParameter(BeforeEvent event, String orderNumber) {
        var current = auth.currentUser();
        if (current.isEmpty()) { event.rerouteTo(SignInView.class); return; }
        this.user = current.get();
        this.orderNumber = orderNumber;
        this.fromPesapal = event.getLocation().getQueryParameters().getParameters().containsKey("from");
        load();
    }

    private void load() {
        Optional<CustomerOrder> found = orders.findForUser(orderNumber, user);
        if (found.isPresent() && found.get().getStatus() == OrderStatus.PENDING_PAYMENT) {
            try {
                payments.refreshOrder(orderNumber);
            } catch (RuntimeException ex) {
                log.warn("Could not verify payment with Pesapal for {}: {}", orderNumber, ex.getMessage());
            }
            found = orders.findForUser(orderNumber, user);
        }
        render(found.orElse(null));
    }

    private void render(CustomerOrder order) {
        removeAll();
        polling = false;
        if (order == null) {
            Div d = new Div(new H2("Order not found"), new Paragraph("We couldn't find that order on your account."));
            d.addClassName("empty-state");
            add(d);
            stopPolling();
            return;
        }

        if (order.getStatus() == OrderStatus.PAID) {
            if (fromPesapal) cart.clear(); // they just paid for what was in the cart
            boolean done = order.getFulfilmentStatus() == FulfilmentStatus.COMPLETED;
            add(banner(done ? VaadinIcon.CHECK_CIRCLE : VaadinIcon.CHECK_CIRCLE, "success",
                    done ? "Enjoy responsibly!" : "Payment confirmed",
                    done ? "Order " + order.getOrderNumber() + " is complete. Thank you for ordering from " + shop.name() + "."
                         : "Thank you! We have order " + order.getOrderNumber() + " and you can follow it below."));
            add(tracker(order));
            if (order.getFulfilmentStatus() == FulfilmentStatus.DELIVERY_FAILED) {
                Paragraph failed = new Paragraph("We couldn't complete your delivery. We will contact you to arrange another attempt"
                        + (shop.phone().isBlank() ? "." : ", or call us on " + shop.phone() + "."));
                failed.addClassName("delivery-failed-note");
                add(failed);
            }
            if (!done) {
                Paragraph idNote = new Paragraph(order.getFulfilmentType() == FulfilmentType.DELIVERY
                        ? "Please have a valid ID ready for the rider. We can only hand over to someone aged " + shop.minAge() + " or over."
                        : "Please bring a valid ID when you collect. We can only hand over to someone aged " + shop.minAge() + " or over.");
                idNote.addClassName("id-check-note");
                add(idNote);
            }
            String code = payments.confirmationCode(order.getOrderNumber());
            if (code != null && !code.isBlank()) {
                Paragraph p = new Paragraph("Payment reference: " + code);
                p.addClassName("muted");
                add(p);
            }
            if (!done) { polling = true; pollMs = TRACK_POLL_MS; }
            else stopPolling();
        } else if (order.getStatus() == OrderStatus.CANCELLED) {
            add(banner(VaadinIcon.CLOSE_CIRCLE, "error", "Order cancelled", "This order was cancelled."));
            stopPolling();
        } else {
            AttemptState state = payments.attemptState(order.getOrderNumber());
            if (state == AttemptState.IN_PROGRESS && polls < MAX_PAYMENT_POLLS) {
                polling = true;
                pollMs = PAYMENT_POLL_MS;
                Div b = banner(VaadinIcon.CLOCK, "pending", "Confirming your payment…",
                        "If you've approved the M-Pesa prompt, this usually takes a few seconds. You can safely leave this page, we'll keep the order.");
                ProgressBar bar = new ProgressBar();
                bar.setIndeterminate(true);
                b.add(bar);
                add(b);
            } else {
                stopPolling();
                String msg = state == AttemptState.IN_PROGRESS
                        ? "We're still waiting for Pesapal to confirm your payment. Check back in a few minutes from My orders."
                        : state == AttemptState.NONE
                            ? "This order is waiting for payment."
                            : "Your payment wasn't completed. You haven't been charged for this attempt.";
                add(banner(VaadinIcon.WARNING, "warning", "Payment not completed", msg));
                Button pay = new Button("Pay " + shop.money(order.getTotal()) + " now", VaadinIcon.LOCK.create());
                pay.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                pay.addClickListener(e -> retry(pay));
                Button check = new Button("Check payment status", e -> { polls = 0; load(); });
                add(new Div(pay, check));
            }
        }
        add(summary(order));
        Button more = new Button("Back to the shop", e -> UI.getCurrent().navigate(HomeView.class));
        Button all = new Button("My orders", e -> UI.getCurrent().navigate(OrdersView.class));
        Div actions = new Div(more, all);
        actions.addClassName("actions-row");
        add(actions);

        if (polling && isAttached()) startPolling(UI.getCurrent());
    }

    /** Received → Packing → Ready → (On the way) → Delivered / Collected. */
    private Div tracker(CustomerOrder order) {
        FulfilmentType type = order.getFulfilmentType();
        List<FulfilmentStatus> steps = FulfilmentStatus.steps(type);
        int current = steps.indexOf(order.getFulfilmentStatus() == FulfilmentStatus.DELIVERY_FAILED
                ? FulfilmentStatus.ON_THE_WAY : order.getFulfilmentStatus());
        Div track = new Div();
        track.addClassName("tracker");
        for (int i = 0; i < steps.size(); i++) {
            Span dot = new Span(i < current || order.getFulfilmentStatus() == FulfilmentStatus.COMPLETED ? "✓" : String.valueOf(i + 1));
            dot.addClassName("tracker-dot");
            Span label = new Span(steps.get(i).label(type));
            label.addClassName("tracker-label");
            Div step = new Div(dot, label);
            step.addClassName("tracker-step");
            if (i < current || order.getFulfilmentStatus() == FulfilmentStatus.COMPLETED) step.addClassName("done");
            else if (i == current) step.addClassName("current");
            track.add(step);
        }
        return track;
    }

    private void retry(Button button) {
        button.setEnabled(false);
        try {
            UI.getCurrent().getPage().setLocation(payments.startPayment(orderNumber, user));
        } catch (RuntimeException ex) {
            log.warn("Retry payment failed for {}: {}", orderNumber, ex.getMessage());
            Notification n = Notification.show("We couldn't start the payment. Please try again shortly.", 5000, Notification.Position.MIDDLE);
            n.addThemeVariants(NotificationVariant.LUMO_ERROR);
            button.setEnabled(true);
        }
    }

    private Div banner(VaadinIcon icon, String kind, String title, String text) {
        Icon i = icon.create();
        Div b = new Div(i, new H2(title), new Paragraph(text));
        b.addClassNames("status-banner", kind);
        return b;
    }

    private Div summary(CustomerOrder o) {
        Div card = new Div(new H3("Order " + o.getOrderNumber()));
        card.addClassName("summary-card");
        Span placed = new Span("Placed " + Ui.DATE_TIME.format(o.getCreatedAt()) + " · " + o.getFulfilmentType().label());
        placed.addClassName("muted");
        card.add(placed, Ui.statusPill(o.getStatus()));
        for (OrderItem i : o.getItems()) {
            card.add(CartView.summaryRow(i.getQuantity() + " × " + i.getItemName(), shop.money(i.getLineTotal()), false));
        }
        card.add(new Hr(),
                CartView.summaryRow("Subtotal", shop.money(o.getSubtotal()), false),
                CartView.summaryRow(o.getFulfilmentType() == FulfilmentType.DELIVERY ? "Delivery" : "Pickup",
                        o.getDeliveryFee() == 0 ? "Free" : shop.money(o.getDeliveryFee()), false),
                CartView.summaryRow("Total", shop.money(o.getTotal()), true));
        if (o.getFulfilmentType() == FulfilmentType.DELIVERY) {
            card.add(new H3("Delivery to"), new Paragraph(o.getDeliveryAddress() + ", " + o.getDeliveryArea()));
        } else {
            card.add(new H3("Collect from"), new Paragraph(shop.address().isBlank() ? shop.name() : shop.address()));
        }
        card.add(new Paragraph("Contact: +" + o.getContactPhone()));
        if (o.getNotes() != null) card.add(new Paragraph("Notes: " + o.getNotes()));
        return card;
    }

    private void startPolling(UI ui) {
        if (pollRegistration != null) { ui.setPollInterval(pollMs); return; }
        pollUi = ui;
        ui.setPollInterval(pollMs);
        pollRegistration = ui.addPollListener(e -> {
            polls++;
            if (pollMs == TRACK_POLL_MS && polls > MAX_TRACK_POLLS) { stopPolling(); return; }
            load();
        });
    }

    private void stopPolling() {
        if (pollRegistration != null) { pollRegistration.remove(); pollRegistration = null; }
        if (pollUi != null) { pollUi.setPollInterval(-1); pollUi = null; }
    }

    @Override
    protected void onAttach(AttachEvent event) {
        if (polling) startPolling(event.getUI());
    }

    @Override
    protected void onDetach(DetachEvent event) {
        stopPolling();
    }
}
