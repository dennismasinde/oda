package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.auth.AuthService;
import io.madden.order.CustomerOrder;
import io.madden.order.OrderService;
import io.madden.order.OrderStatus;

import java.util.List;

@Route(value = "orders", layout = MainLayout.class)
@PageTitle("My orders")
public class OrdersView extends Div implements BeforeEnterObserver {

    private final AuthService auth;
    private final OrderService orders;
    private final ShopConfig shop;

    public OrdersView(AuthService auth, OrderService orders, ShopConfig shop) {
        this.auth = auth;
        this.orders = orders;
        this.shop = shop;
        addClassName("page");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        var user = auth.currentUser();
        if (user.isEmpty()) { event.rerouteTo(SignInView.class); return; }
        removeAll();
        Div heading = new Div(new Span("YOUR ACCOUNT"), new H1("My orders"));
        heading.addClassName("page-heading");
        heading.getComponentAt(0).getElement().getClassList().add("eyebrow");
        heading.getComponentAt(1).getElement().getClassList().add("page-title");
        add(heading);

        List<CustomerOrder> list = orders.listForUser(user.get());
        if (list.isEmpty()) {
            Div empty = new Div(new Paragraph("You haven't ordered yet."),
                    new Button("Browse the shop", e -> UI.getCurrent().navigate(HomeView.class)));
            empty.addClassName("empty-state");
            add(empty);
            return;
        }
        Grid<CustomerOrder> grid = new Grid<>();
        grid.addColumn(CustomerOrder::getOrderNumber).setHeader("Order").setAutoWidth(true);
        grid.addColumn(o -> Ui.DATE_TIME.format(o.getCreatedAt())).setHeader("Placed").setAutoWidth(true);
        grid.addColumn(o -> o.getFulfilmentType().label()).setHeader("Type").setAutoWidth(true);
        grid.addColumn(o -> shop.money(o.getTotal())).setHeader("Total").setAutoWidth(true);
        grid.addComponentColumn(o -> o.getStatus() == OrderStatus.PAID
                ? statusSpan(o.getFulfilmentStatus().label(o.getFulfilmentType()), "paid")
                : Ui.statusPill(o.getStatus())).setHeader("Status").setAutoWidth(true);
        grid.addComponentColumn(o -> {
            Button view = new Button("View", e -> UI.getCurrent().navigate(OrderConfirmationView.class, o.getOrderNumber()));
            view.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            return view;
        }).setAutoWidth(true);
        grid.setItems(list);
        grid.setAllRowsVisible(true);
        add(grid);
    }

    private static Span statusSpan(String text, String kind) {
        Span s = new Span(text);
        s.addClassNames("status-pill", kind);
        return s;
    }
}
