package io.madden.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.auth.AdminAccount;
import io.madden.auth.AuthService;
import io.madden.order.CustomerOrder;
import io.madden.order.FulfilmentStatus;
import io.madden.order.OrderItem;
import io.madden.order.OrderService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * What a delivery person sees: only the orders handed to them, with the customer's phone and address, the reminder
 * to check ID, and two big buttons to record whether the delivery succeeded. Owners can open it too.
 */
@Route(value = "deliveries", layout = MainLayout.class)
@PageTitle("My deliveries")
public class DeliveriesView extends Div implements BeforeEnterObserver {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ShopConfig.ZONE);

    private final AuthService auth;
    private final OrderService orders;
    private final ShopConfig shop;

    public DeliveriesView(AuthService auth, OrderService orders, ShopConfig shop) {
        this.auth = auth;
        this.orders = orders;
        this.shop = shop;
        addClassName("page");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (auth.currentUser().isEmpty()) { event.rerouteTo(SignInView.class); return; }
        if (auth.currentAdmin().filter(a -> a.getRole().canDeliver()).isEmpty()) { event.forwardTo(HomeView.class); return; }
        build();
    }

    private void build() {
        removeAll();
        AdminAccount me = auth.currentAdmin().orElseThrow();

        Button refresh = new Button("Refresh", e -> build());
        refresh.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        add(PageHeading.of("DELIVERIES", "My deliveries", "Orders handed to you. Check the customer's ID before handing over."), refresh);

        List<CustomerOrder> active = orders.activeDeliveries(me.getEmail());
        add(new H2("To deliver (" + active.size() + ")"));
        if (active.isEmpty()) {
            Paragraph none = new Paragraph("Nothing assigned to you right now.");
            none.addClassName("muted");
            add(none);
        } else {
            Div list = new Div();
            list.addClassName("delivery-list");
            for (CustomerOrder o : active) list.add(card(o));
            add(list);
        }

        List<CustomerOrder> recent = orders.recentDeliveries(me.getEmail());
        if (!recent.isEmpty()) {
            add(new H2("Recently finished"));
            Grid<CustomerOrder> g = new Grid<>();
            g.addColumn(CustomerOrder::getOrderNumber).setHeader("Order").setAutoWidth(true);
            g.addColumn(CustomerOrder::getCustomerName).setHeader("Customer");
            g.addComponentColumn(o -> AdminUi.pill(o.getFulfilmentStatus().label(o.getFulfilmentType()),
                    o.getFulfilmentStatus() == FulfilmentStatus.COMPLETED ? "pill-green" : "pill-red")).setHeader("Outcome").setAutoWidth(true);
            g.addColumn(o -> o.getDeliveryUpdatedAt() == null ? "" : WHEN.format(o.getDeliveryUpdatedAt())).setHeader("When").setAutoWidth(true);
            g.addColumn(o -> o.getDeliveryNote() == null ? "" : o.getDeliveryNote()).setHeader("Note");
            g.setItems(recent);
            g.setAllRowsVisible(true);
            add(g);
        }
    }

    private Div card(CustomerOrder o) {
        Div card = new Div();
        card.addClassName("delivery-card");

        H3 name = new H3(o.getCustomerName());
        Div meta = new Div(new Span(o.getOrderNumber() + " · " + shop.money(o.getTotal())
                + (o.getDispatchedAt() == null ? "" : " · sent out " + WHEN.format(o.getDispatchedAt()))));
        meta.addClassName("delivery-meta");

        String where = o.getDeliveryAddress() + ", " + o.getDeliveryArea();
        Paragraph address = new Paragraph(where);
        Anchor call = new Anchor("tel:+" + o.getContactPhone(), "Call +" + o.getContactPhone());
        Anchor map = new Anchor("https://www.google.com/maps/search/?api=1&query="
                + URLEncoder.encode(where, StandardCharsets.UTF_8), "Open in Maps");
        map.setTarget("_blank");
        map.getElement().setAttribute("rel", "noopener");
        Div links = new Div(call, map);
        links.addClassName("delivery-links");
        card.add(name, meta, address, links);

        if (o.getNotes() != null) {
            Paragraph notes = new Paragraph("Customer note: " + o.getNotes());
            notes.addClassName("muted");
            card.add(notes);
        }
        Paragraph id = new Paragraph("ID check required: date of birth given "
                + (o.getCustomerDob() == null ? "(none recorded)" : o.getCustomerDob().toString()) + ". Must be " + shop.minAge() + " or over.");
        id.addClassName("id-check-note");
        card.add(id);

        Div items = new Div();
        items.addClassName("delivery-items");
        for (OrderItem i : o.getItems()) items.add(new Div(new Span(i.getQuantity() + " × " + i.getItemName())));
        card.add(items);

        Button delivered = new Button("Delivered", e ->
                DeliveryDialogs.delivered(o, shop.minAge(), () -> auth.currentAdmin().orElse(null), orders, this::build));
        delivered.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button failed = new Button("Couldn't deliver", e ->
                DeliveryDialogs.failed(o, () -> auth.currentAdmin().orElse(null), orders, this::build));
        failed.addThemeVariants(ButtonVariant.LUMO_ERROR);
        Div actions = new Div(delivered, failed);
        actions.addClassName("delivery-actions");
        card.add(actions);
        return card;
    }
}
