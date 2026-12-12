package io.madden.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import io.madden.catalog.Product;
import io.madden.order.CustomerOrder;
import io.madden.order.FulfilmentStatus;
import io.madden.order.OrderStatus;
import io.madden.report.ReportService;
import io.madden.shop.ShopStatusService;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import static io.madden.ui.AdminUi.*;

/**
 * What needs attention (orders to fulfil, stock running low) for everyone on staff. Sales figures, the
 * 7-day chart and best sellers are shown only to roles that may view reports.
 */
class OverviewPanel extends Div {

    OverviewPanel(AdminServices s, PanelHost host) {
        addClassName("admin-panel");

        if (s.role().canManageOrders()) add(statusCard(s, host));

        ReportService.Summary sum = s.reports.summary();
        boolean money = s.role().canViewReports();

        Div metrics = new Div();
        metrics.addClassName("metric-row");
        if (money) {
            metrics.add(metric("Sales today", s.money(sum.todayRevenue()), sum.todayOrders() + " paid order(s)", VaadinIcon.WALLET),
                    metric("Last 30 days", s.money(sum.monthRevenue()), "Last 7 days " + s.money(sum.weekRevenue()), VaadinIcon.CHART_LINE));
        }
        metrics.add(metric("To fulfil", String.valueOf(sum.toFulfil()), sum.awaitingPayment() + " awaiting payment", VaadinIcon.CART),
                metric("Stock alerts", String.valueOf(sum.lowStock() + sum.outOfStock()), sum.outOfStock() + " out of stock", VaadinIcon.WARNING));
        add(metrics);
        if (money) add(chartCard(s, sum));

        Div side = new Div();
        side.addClassName("admin-side-stack");
        if (s.role().canManageCatalog()) side.add(lowCard(s, host));
        if (money) side.add(topCard(s, sum));

        if (s.role().canManageOrders()) {
            Grid<CustomerOrder> recent = styledGrid();
            recent.addColumn(CustomerOrder::getOrderNumber).setHeader("Order").setAutoWidth(true);
            recent.addColumn(CustomerOrder::getCustomerName).setHeader("Customer");
            recent.addColumn(o -> o.getFulfilmentType().label()).setHeader("Type").setAutoWidth(true);
            recent.addColumn(o -> s.money(o.getTotal())).setHeader("Total").setAutoWidth(true);
            recent.addComponentColumn(o -> o.getStatus() == OrderStatus.PAID
                    ? pill(o.getFulfilmentStatus().label(o.getFulfilmentType()), o.getFulfilmentStatus() == FulfilmentStatus.COMPLETED ? "pill-grey"
                            : o.getFulfilmentStatus() == FulfilmentStatus.DELIVERY_FAILED ? "pill-red" : "pill-green")
                    : Ui.statusPill(o.getStatus())).setHeader("Status").setAutoWidth(true);
            recent.addColumn(o -> DATE.format(o.getCreatedAt())).setHeader("Placed").setAutoWidth(true);
            recent.setItems(s.orders.findTop200ByOrderByCreatedAtDesc().stream().limit(8).toList());
            Div recentCard = card(cardHead("Recent orders", null), recent);
            recentCard.addClassName("grow");
            Div split = new Div(recentCard, side);
            split.addClassName("admin-split");
            add(split);
        } else if (side.getChildren().findAny().isPresent()) {
            add(side);
        }

        if (money) {
            Paragraph note = new Paragraph("Sales count PAID orders (delivery fees included), by the day they were paid, in Nairobi time.");
            note.addClassName("muted");
            add(note);
        }
    }

    private static Div statusCard(AdminServices s, PanelHost host) {
        ShopStatusService.Status st = s.shopStatus.current();
        Checkbox accepting = new Checkbox("Accepting online orders (within trading hours: " + st.hours() + ", Nairobi time)", st.manuallyOpen());
        TextField notice = new TextField("Message shown while paused (optional)");
        notice.setWidthFull();
        notice.setMaxLength(300);
        notice.setValue(st.notice() == null ? "" : st.notice());
        Button save = primary("Save", VaadinIcon.CHECK, e -> {
            try {
                s.shopStatus.update(s.requireAdmin("Orders"), accepting.getValue(), notice.getValue());
                Notification.show(accepting.getValue() ? "Online ordering is on" : "Online ordering is paused");
                host.refresh();
            } catch (Exception ex) { fail(ex); }
        });
        HorizontalLayout form = new HorizontalLayout(accepting, notice, save);
        form.setAlignItems(FlexComponent.Alignment.END);
        form.setWidthFull();
        Span state = !st.manuallyOpen() ? pill("Paused by staff", "pill-amber")
                : !st.withinHours() ? pill("Closed: outside trading hours", "pill-grey")
                : pill("Open for online orders", "pill-green");
        return card(cardHead("Online ordering", state), form);
    }

    private static Div chartCard(AdminServices s, ReportService.Summary sum) {
        long max = sum.last7().stream().mapToLong(ReportService.DayTotal::revenue).max().orElse(0);
        Div chart = new Div();
        chart.addClassName("bar-chart");
        DateTimeFormatter label = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);
        for (ReportService.DayTotal d : sum.last7()) {
            double pct = max == 0 ? 0 : Math.max(2.0, 100.0 * d.revenue() / max);
            Div bar = new Div();
            bar.addClassName("bar");
            bar.getStyle().set("height", String.format(Locale.ENGLISH, "%.1f%%", pct));
            bar.getElement().setAttribute("title", d.day() + ": " + s.money(d.revenue()) + " from " + d.orders() + " order(s)");
            Div track = new Div(bar);
            track.addClassName("bar-track");
            Span value = new Span(d.revenue() == 0 ? "" : compact(d.revenue()));
            value.addClassName("bar-value");
            Span day = new Span(d.day().format(label));
            day.addClassName("bar-label");
            Div col = new Div(value, track, day);
            col.addClassName("bar-col");
            chart.add(col);
        }
        return card(cardHead("Last 7 days", null), chart);
    }

    private static Div topCard(AdminServices s, ReportService.Summary sum) {
        Div list = new Div();
        if (sum.topProducts().isEmpty()) {
            Span none = new Span("No sales in the last 30 days.");
            none.addClassName("muted");
            list.add(none);
        }
        for (var t : sum.topProducts()) {
            Span name = new Span(t.name());
            name.addClassName("low-name");
            Span figures = new Span(t.units() + " sold · " + s.money(t.revenue()));
            figures.addClassName("muted");
            Div row = new Div(name, figures);
            row.addClassName("low-row");
            list.add(row);
        }
        return card(cardHead("Best sellers (30 days)", null), list);
    }

    private static Div lowCard(AdminServices s, PanelHost host) {
        Div list = new Div();
        list.addClassName("low-list");
        List<Product> low = s.products.lowStock().stream().limit(6).toList();
        if (low.isEmpty()) {
            Span none = new Span("Nothing is running low.");
            none.addClassName("muted");
            list.add(none);
        }
        for (Product p : low) {
            Span name = new Span(p.getName() + (p.sizeLabel().isBlank() ? "" : " · " + p.sizeLabel()));
            name.addClassName("low-name");
            Div row = new Div(thumb(p), name, p.getStock() <= 0 ? pill("Out of stock", "pill-red") : pill(p.getStock() + " left", "pill-amber"));
            row.addClassName("low-row");
            list.add(row);
        }
        Button manage = new Button("Stock", e -> host.show("Stock"));
        manage.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        return card(cardHead("Running low", manage), list);
    }
}
