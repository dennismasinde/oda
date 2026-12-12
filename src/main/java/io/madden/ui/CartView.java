package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.cart.CartService;
import io.madden.cart.PricedCart;
import io.madden.cart.PricingService;
import io.madden.catalog.Product;
import io.madden.order.DeliveryFeeService;

@Route(value = "cart", layout = MainLayout.class)
@PageTitle("Your cart")
public class CartView extends Div {

    private final CartService cart;
    private final PricingService pricing;
    private final DeliveryFeeService fees;
    private final ShopConfig shop;

    public CartView(CartService cart, PricingService pricing, DeliveryFeeService fees, ShopConfig shop) {
        this.cart = cart;
        this.pricing = pricing;
        this.fees = fees;
        this.shop = shop;
        addClassName("page");
        refresh();
    }

    private void refresh() {
        removeAll();
        PricedCart priced = pricing.price(cart.lines());
        priced.unavailableIds().forEach(cart::remove); // products that were unpublished or deleted

        Div heading = new Div(new Span("YOUR SELECTION"), new H1("Your cart"));
        heading.addClassName("page-heading");
        heading.getComponentAt(0).getElement().getClassList().add("eyebrow");
        heading.getComponentAt(1).getElement().getClassList().add("page-title");
        add(heading);

        if (priced.isEmpty()) {
            Button menuBtn = new Button("Browse the shop", e -> UI.getCurrent().navigate(HomeView.class));
            menuBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            Div empty = new Div(new Paragraph("Your cart is empty."), menuBtn);
            empty.addClassName("empty-state");
            add(empty);
            return;
        }

        Div lines = new Div();
        lines.addClassName("cart-lines");
        for (PricedCart.PricedLine line : priced.lines()) lines.add(row(line));

        Div summary = new Div();
        summary.addClassName("summary-card");
        summary.add(new H3("Order summary"), summaryRow("Subtotal", shop.money(priced.subtotal()), false));
        String feeNote = "Delivery fee (" + shop.money(fees.feeFor(io.madden.order.FulfilmentType.DELIVERY, 0)) + ") is added at checkout; pickup is free.";
        if (fees.freeOver() > 0) feeNote += " Free delivery over " + shop.money(fees.freeOver()) + ".";
        Paragraph note = new Paragraph(feeNote);
        note.addClassName("muted");
        summary.add(note);
        Paragraph age = new Paragraph("You must be " + shop.minAge() + " or over. We check ID when your order is handed over.");
        age.addClassName("age-note");
        summary.add(age);
        for (String issue : priced.issues()) {
            Paragraph w = new Paragraph(issue + " Remove it to continue.");
            w.addClassName("notice-warning");
            summary.add(w);
        }
        Button checkout = new Button("Checkout", VaadinIcon.ARROW_RIGHT.create());
        checkout.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        checkout.setWidthFull();
        checkout.setEnabled(!priced.hasIssues());
        checkout.addClickListener(e -> UI.getCurrent().navigate(CheckoutView.class));
        summary.add(checkout);

        Div layout = new Div(lines, summary);
        layout.addClassName("two-col");
        add(layout);
    }

    private Div row(PricedCart.PricedLine line) {
        Product m = line.item();
        Image img = new Image(m.imageSrc(), m.getName());
        img.addClassName("cart-thumb");

        Span name = new Span(m.getName());
        name.addClassName("product-name");
        Span unit = new Span(shop.money(line.unitPrice()) + " each" + (m.specLine().isBlank() ? "" : " · " + m.specLine()));
        unit.addClassName("muted");
        Div info = new Div(name, unit);
        info.addClassName("cart-info");

        int max = Math.max(1, Math.min(CartService.MAX_PER_LINE, m.maxOrderable()));
        IntegerField qty = new IntegerField();
        qty.setStepButtonsVisible(true);
        qty.setMin(1);
        qty.setMax(max);
        qty.setValue(Math.min(line.quantity(), max));
        qty.setWidth("8em");
        qty.setAriaLabel("Quantity of " + m.getName());
        qty.addValueChangeListener(e -> {
            if (!e.isFromClient()) return;
            Integer v = e.getValue();
            cart.setQuantity(m.getId(), v == null ? 1 : v, m.maxOrderable());
            refresh();
        });

        Span total = new Span(shop.money(line.lineTotal()));
        total.addClassName("line-total");

        Button remove = new Button(VaadinIcon.TRASH.create());
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        remove.setAriaLabel("Remove " + m.getName());
        remove.addClickListener(e -> { cart.remove(m.getId()); refresh(); });

        Div row = new Div(img, info, qty, total, remove);
        row.addClassName("cart-row");
        return row;
    }

    static Div summaryRow(String label, String value, boolean strong) {
        Div r = new Div(new Span(label), new Span(value));
        r.addClassName("summary-row");
        if (strong) r.addClassName("summary-total");
        return r;
    }
}
