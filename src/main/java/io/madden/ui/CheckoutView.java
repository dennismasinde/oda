package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.auth.AuthService;
import io.madden.auth.CustomerRepository;
import io.madden.auth.ShopUser;
import io.madden.cart.CartService;
import io.madden.cart.PricedCart;
import io.madden.cart.PricingService;
import io.madden.order.*;
import io.madden.payment.PaymentService;
import io.madden.shop.ShopStatusService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;

/**
 * Checkout: delivery or pickup, contact phone, date of birth, live total (subtotal + delivery fee), then creates the
 * order and sends the customer to Pesapal's hosted payment page.
 */
@Route(value = "checkout", layout = MainLayout.class)
@PageTitle("Checkout")
public class CheckoutView extends Div implements BeforeEnterObserver {

    private static final Logger log = LoggerFactory.getLogger(CheckoutView.class);

    private final AuthService auth;
    private final CartService cart;
    private final PricingService pricing;
    private final OrderService orders;
    private final PaymentService payments;
    private final DeliveryFeeService fees;
    private final ShopStatusService status;
    private final ShopConfig shop;
    private final CustomerRepository customers;

    private final RadioButtonGroup<FulfilmentType> type = new RadioButtonGroup<>("How would you like it?");
    private final TextField name = new TextField("Full name");
    private final TextField phone = new TextField("Contact phone number");
    private final DatePicker dob = new DatePicker("Date of birth");
    private final TextField area = new TextField("Estate / area");
    private final TextField address = new TextField("Street, building and house / door number");
    private final TextArea notes = new TextArea("Notes for the rider (optional)");
    private final Span feeLabel = new Span("Delivery fee");
    private final Span deliveryValue = new Span();
    private final Span totalValue = new Span();
    private final Paragraph minimumNote = new Paragraph();
    private final Paragraph pickupNote = new Paragraph();
    private Button payButton;
    private ShopUser user;
    private long subtotal;

    public CheckoutView(AuthService auth, CartService cart, PricingService pricing, OrderService orders,
                        PaymentService payments, DeliveryFeeService fees, ShopStatusService status, ShopConfig shop,
                        CustomerRepository customers) {
        this.auth = auth;
        this.cart = cart;
        this.pricing = pricing;
        this.orders = orders;
        this.payments = payments;
        this.fees = fees;
        this.status = status;
        this.shop = shop;
        this.customers = customers;
        addClassName("page");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        var current = auth.currentUser();
        if (current.isEmpty()) { event.rerouteTo(SignInView.class); return; }
        PricedCart priced = pricing.price(cart.lines());
        if (priced.isEmpty() || priced.hasIssues()) { event.forwardTo(CartView.class); return; }
        this.user = current.get();
        this.subtotal = priced.subtotal();
        build(priced);
    }

    private void build(PricedCart priced) {
        removeAll();
        Div titleBlock = new Div(new Span("ALMOST THERE"), new H1("Checkout"));
        titleBlock.addClassName("page-heading");
        titleBlock.getComponentAt(0).getElement().getClassList().add("eyebrow");
        titleBlock.getComponentAt(1).getElement().getClassList().add("page-title");

        type.setItems(FulfilmentType.values());
        type.setItemLabelGenerator(FulfilmentType::label);
        type.setValue(FulfilmentType.DELIVERY);
        type.addValueChangeListener(e -> onTypeChanged());

        name.setValue(user.displayName());
        customers.findByGoogleSub(user.googleSub()).ifPresent(c -> {
            if (c.getPhone() != null) phone.setValue(c.getPhone());
            if (c.getDateOfBirth() != null) dob.setValue(c.getDateOfBirth());
        });
        dob.setMax(LocalDate.now(ShopConfig.ZONE));
        dob.setHelperText("You must be " + shop.minAge() + " or over. We check ID when your order is handed over.");
        phone.setPlaceholder("0712 345 678");
        phone.setHelperText("We call this number if there's a problem, and Pesapal uses it for M-Pesa.");
        notes.setMaxLength(500);
        notes.setPlaceholder("Gate code, landmarks, who to ask for…");

        pickupNote.setText("Collect your order at " + (shop.address().isBlank() ? shop.name() : shop.address())
                + ". We'll mark it ready once it's packed. Bring a valid ID.");
        pickupNote.addClassName("muted");
        minimumNote.addClassName("notice-warning");

        Div formCard = new Div(new H3("Your details"), type, name, phone, dob, area, address, pickupNote, notes);
        formCard.addClassName("form-card");

        Div summary = new Div(new H3("Order summary"));
        summary.addClassName("summary-card");
        for (PricedCart.PricedLine l : priced.lines()) {
            summary.add(CartView.summaryRow(l.quantity() + " × " + l.item().getName(), shop.money(l.lineTotal()), false));
        }
        summary.add(new Hr());
        summary.add(CartView.summaryRow("Subtotal", shop.money(subtotal), false));
        Div deliveryRow = new Div(feeLabel, deliveryValue);
        deliveryRow.addClassName("summary-row");
        Div totalRow = new Div(new Span("Total"), totalValue);
        totalRow.addClassNames("summary-row", "summary-total");
        summary.add(deliveryRow, totalRow, minimumNote);

        payButton = new Button("Pay with Pesapal", VaadinIcon.LOCK.create());
        payButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        payButton.setWidthFull();
        payButton.addClickListener(e -> submit());
        Paragraph secure = new Paragraph("You'll be taken to Pesapal's secure page to pay with M-Pesa or card, then brought back here to follow your order.");
        secure.addClassName("muted");
        summary.add(payButton, secure);

        Div layout = new Div(formCard, summary);
        layout.addClassName("two-col");
        add(titleBlock, layout);
        onTypeChanged();
    }

    private void onTypeChanged() {
        FulfilmentType t = type.getValue() == null ? FulfilmentType.DELIVERY : type.getValue();
        boolean delivery = t == FulfilmentType.DELIVERY;
        area.setVisible(delivery);
        address.setVisible(delivery);
        pickupNote.setVisible(!delivery);
        long fee = fees.feeFor(t, subtotal);
        feeLabel.setText(delivery ? "Delivery fee" : "Pickup");
        deliveryValue.setText(fee == 0 ? "Free" : shop.money(fee));
        totalValue.setText(shop.money(subtotal + fee));
        boolean belowMinimum = delivery && fees.minimumOrder() > 0 && subtotal < fees.minimumOrder();
        minimumNote.setVisible(belowMinimum);
        if (belowMinimum) minimumNote.setText("The minimum order for delivery is " + shop.money(fees.minimumOrder()) + ". Add a little more, or choose pickup.");
        payButton.setEnabled(!belowMinimum);
    }

    private static boolean require(TextField f, String message) {
        boolean bad = f.getValue() == null || f.getValue().isBlank();
        f.setInvalid(bad);
        if (bad) f.setErrorMessage(message);
        return !bad;
    }

    private boolean validate(boolean delivery) {
        boolean ok = require(name, "Enter your name");
        boolean phoneOk = require(phone, "Enter a phone number");
        if (phoneOk && !PhoneNumbers.isValidKenyan(phone.getValue())) {
            phone.setInvalid(true);
            phone.setErrorMessage("Enter a valid Kenyan number, e.g. 0712 345 678");
            phoneOk = false;
        }
        ok &= phoneOk;
        LocalDate born = dob.getValue();
        if (born == null) {
            dob.setInvalid(true);
            dob.setErrorMessage("Enter your date of birth");
            ok = false;
        } else if (!io.madden.order.AgeCheck.isAtLeast(born, ShopConfig.today(), shop.minAge())) {
            dob.setInvalid(true);
            dob.setErrorMessage("You must be " + shop.minAge() + " or over to order alcohol");
            ok = false;
        } else {
            dob.setInvalid(false);
        }
        if (delivery) {
            ok &= require(area, "Enter your estate or area");
            ok &= require(address, "Enter your delivery address");
        }
        return ok;
    }

    private void submit() {
        FulfilmentType t = type.getValue() == null ? FulfilmentType.DELIVERY : type.getValue();
        if (!validate(t == FulfilmentType.DELIVERY)) {
            Notification.show("Please fix the highlighted fields.", 3000, Notification.Position.MIDDLE);
            return;
        }
        payButton.setEnabled(false);
        CustomerOrder order = null;
        try {
            order = orders.placeOrder(user, cart.lines(), new OrderService.OrderRequest(t, name.getValue(), phone.getValue(),
                    area.getValue(), address.getValue(), notes.getValue(), dob.getValue()));
            String checkoutUrl = payments.startPayment(order.getOrderNumber(), user);
            UI.getCurrent().getPage().setLocation(checkoutUrl); // same tab; Pesapal sends the customer back to /order/...
        } catch (IllegalArgumentException | IllegalStateException ex) {
            if (order == null) {
                error(ex.getMessage());
            } else {
                log.warn("Payment start failed for order {}: {}", order.getOrderNumber(), ex.getMessage());
                paymentUnavailable(order);
            }
        } catch (RuntimeException ex) {
            log.warn("Checkout failed: {}", ex.toString());
            if (order == null) error("Something went wrong placing your order. Please try again.");
            else paymentUnavailable(order);
        } finally {
            payButton.setEnabled(true);
        }
    }

    /** The order exists but Pesapal couldn't be reached: send the customer to the order page, which has a retry button. */
    private void paymentUnavailable(CustomerOrder order) {
        error("We couldn't start the payment. Your order is saved, you can retry on the next page.");
        UI.getCurrent().navigate(OrderConfirmationView.class, order.getOrderNumber());
    }

    private void error(String message) {
        Notification n = Notification.show(message, 6000, Notification.Position.MIDDLE);
        n.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
