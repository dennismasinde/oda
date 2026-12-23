package io.madden.ui;

import com.vaadin.flow.component.Component;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Locale;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.shared.Registration;
import io.madden.order.CustomerOrder;
import io.madden.order.FulfilmentType;
import io.madden.order.FulfilmentStatus;
import io.madden.order.OrderItem;
import io.madden.order.OrderStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static io.madden.ui.AdminUi.*;

/** The fulfilment board (paid orders moving through New → Packing → Ready → On the way) and the full order history. */
class OrdersPanel extends Div {

    private static final int POLL_MS = 15000;
    private static final List<FulfilmentStatus> COLUMNS =
            List.of(FulfilmentStatus.NEW, FulfilmentStatus.PACKING, FulfilmentStatus.READY, FulfilmentStatus.ON_THE_WAY);

    private final AdminServices s;
    private final PanelHost host;
    private final Div board = new Div();
    private final Map<String, Object> st;
    private final AtomicReference<List<CustomerOrder>> shownOrders = new AtomicReference<>(List.of());

    private enum Filter {
        ALL("All"), PAID("Paid"), PENDING("Awaiting payment"), FAILED("Delivery failed"), CANCELLED("Cancelled");
        private final String label;
        Filter(String label) { this.label = label; }
        boolean matches(CustomerOrder o) {
            OrderStatus x = o.getStatus();
            return switch (this) {
                case ALL -> true;
                case PAID -> x == OrderStatus.PAID;
                case PENDING -> x == OrderStatus.PENDING_PAYMENT;
                case FAILED -> x == OrderStatus.PAID && o.getFulfilmentStatus() == FulfilmentStatus.DELIVERY_FAILED;
                case CANCELLED -> x != OrderStatus.PAID && x != OrderStatus.PENDING_PAYMENT;
            };
        }
    }
    private UI pollUi;
    private Registration pollRegistration;

    OrdersPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        this.st = host.state();
        addClassName("admin-panel");
        host.headerAction(csvButton("Export CSV", "orders.csv", () -> {
            StringBuilder sb = new StringBuilder("Order,Customer,Email,Type,Total (KES),Payment,Fulfilment,Rider,Placed\n");
            for (CustomerOrder o : shownOrders.get())
                sb.append(csvCell(o.getOrderNumber())).append(',').append(csvCell(o.getCustomerName())).append(',').append(csvCell(o.getCustomerEmail())).append(',')
                  .append(csvCell(o.getFulfilmentType().label())).append(',').append(o.getTotal()).append(',').append(o.getStatus()).append(',')
                  .append(csvCell(o.getStatus() == OrderStatus.PAID ? o.getFulfilmentStatus().label(o.getFulfilmentType()) : "")).append(',')
                  .append(csvCell(o.getAssignedTo())).append(',').append(csvCell(DATE.format(o.getCreatedAt()))).append('\n');
            return sb.toString();
        }));

        Button refresh = new Button("Refresh", VaadinIcon.REFRESH.create(), e -> renderBoard());
        refresh.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Paragraph note = new Paragraph("Orders appear here once paid and the board refreshes every 15 seconds. "
                + "Press the button on an order to move it to the next step; customers see the progress on their order page. "
                + "Handing an order over needs you to confirm you checked the customer's ID.");
        note.addClassName("muted");
        add(card(cardHead("Fulfilment board", refresh), note, board));
        renderBoard();
        add(historyCard());
    }

    // ------------------------------------------------------------------ fulfilment board

    private void renderBoard() {
        board.removeAll();
        List<CustomerOrder> queue = s.orders.findFulfilmentQueue(OrderStatus.PAID, FulfilmentStatus.COMPLETED);
        Div cols = new Div();
        cols.addClassName("kanban");
        for (FulfilmentStatus st : columnsFor(queue)) {
            List<CustomerOrder> mine = queue.stream().filter(o -> o.getFulfilmentStatus() == st).toList();
            Span title = new Span(columnTitle(st) + " · " + mine.size());
            title.addClassName("kanban-title");
            Div col = new Div(title);
            col.addClassName("kanban-col");
            if (mine.isEmpty()) {
                Span empty = new Span("Nothing here");
                empty.addClassName("muted");
                col.add(empty);
            }
            for (CustomerOrder o : mine) col.add(orderCard(o, st));
            cols.add(col);
        }
        board.add(cols);
    }

    /** The usual four columns, plus "Delivery failed" while any order is waiting to be sent out again. */
    private static List<FulfilmentStatus> columnsFor(List<CustomerOrder> queue) {
        boolean anyFailed = queue.stream().anyMatch(o -> o.getFulfilmentStatus() == FulfilmentStatus.DELIVERY_FAILED);
        if (!anyFailed) return COLUMNS;
        List<FulfilmentStatus> cols = new java.util.ArrayList<>(COLUMNS);
        cols.add(FulfilmentStatus.DELIVERY_FAILED);
        return cols;
    }

    private static String columnTitle(FulfilmentStatus st) {
        return switch (st) {
            case NEW -> "New";
            case PACKING -> "Packing";
            case READY -> "Ready";
            case ON_THE_WAY -> "On the way";
            case DELIVERY_FAILED -> "Delivery failed";
            case COMPLETED -> "Done";
        };
    }

    private Div orderCard(CustomerOrder o, FulfilmentStatus st) {
        Span number = new Span(o.getOrderNumber());
        number.addClassName("order-number");
        Span type = pill(o.getFulfilmentType().label(), o.getFulfilmentType() == FulfilmentType.DELIVERY ? "pill-amber" : "pill-green");
        Div head = new Div(number, type);
        head.addClassName("order-card-head");

        long mins = o.getPaidAt() == null ? 0 : Math.max(0, Duration.between(o.getPaidAt(), Instant.now()).toMinutes());
        Span age = new Span(mins + " min ago · " + o.getCustomerName() + " · +" + o.getContactPhone());
        age.addClassName("muted");

        Div lines = new Div();
        lines.addClassName("order-lines");
        for (OrderItem i : o.getItems()) lines.add(new Div(new Span(i.getQuantity() + " × " + i.getItemName())));

        Div card = new Div(head, age, lines);
        card.addClassName("order-card");
        if (o.getFulfilmentType() == FulfilmentType.DELIVERY) {
            Span where = new Span(o.getDeliveryAddress() + ", " + o.getDeliveryArea());
            where.addClassName("order-where");
            card.add(where);
        }
        if (o.getNotes() != null) {
            Span n = new Span("Note: " + o.getNotes());
            n.addClassName("order-note");
            card.add(n);
        }
        if (st.handoverNeedsIdCheck(o.getFulfilmentType())) {
            Span id = new Span("ID check required at handover");
            id.addClassName("order-note");
            card.add(id);
        }
        boolean delivery = o.getFulfilmentType() == FulfilmentType.DELIVERY;
        if (delivery && o.getAssignedTo() != null && (st == FulfilmentStatus.ON_THE_WAY || st == FulfilmentStatus.DELIVERY_FAILED)) {
            Span rider = new Span("Rider: " + o.getAssignedTo());
            rider.addClassName("order-note");
            card.add(rider);
        }
        if (st == FulfilmentStatus.DELIVERY_FAILED && o.getDeliveryNote() != null) {
            Span why = new Span("Failed: " + o.getDeliveryNote());
            why.addClassName("order-note");
            card.add(why);
        }
        if (delivery && (st == FulfilmentStatus.READY || st == FulfilmentStatus.DELIVERY_FAILED)) {
            // Delivery orders are handed to a named rider, who is told and who records the outcome.
            Button send = new Button(st.actionLabel(o.getFulfilmentType()), VaadinIcon.ARROW_RIGHT.create(),
                    e -> DeliveryDialogs.dispatch(o, () -> s.requireAdmin("Orders"), s.orderService, this::renderBoard));
            send.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            send.setWidthFull();
            card.add(send);
        } else if (delivery && st == FulfilmentStatus.ON_THE_WAY) {
            Button done = new Button("Delivered", e ->
                    DeliveryDialogs.delivered(o, s.shop.minAge(), () -> s.requireAdmin("Orders"), s.orderService, this::renderBoard));
            done.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            Button failed = new Button("Couldn't deliver", e ->
                    DeliveryDialogs.failed(o, () -> s.requireAdmin("Orders"), s.orderService, this::renderBoard));
            failed.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
            Button change = new Button("Change rider", e ->
                    DeliveryDialogs.dispatch(o, () -> s.requireAdmin("Orders"), s.orderService, this::renderBoard));
            change.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            Div row = new Div(done, failed);
            row.addClassName("delivery-actions");
            card.add(row, change);
        } else {
            Button next = new Button(st.actionLabel(o.getFulfilmentType()), VaadinIcon.ARROW_RIGHT.create(), e -> advance(o, st));
            next.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            next.setWidthFull();
            card.add(next);
        }
        return card;
    }

    /** Moves an order on; the step that hands alcohol to the customer first asks the person to confirm an ID check. */
    private void advance(CustomerOrder o, FulfilmentStatus st) {
        if (!st.handoverNeedsIdCheck(o.getFulfilmentType())) { doAdvance(o, st, false); return; }
        Dialog d = new Dialog();
        d.setHeaderTitle("Hand over " + o.getOrderNumber());
        int min = s.shop.minAge();
        Paragraph p1 = new Paragraph("Check the customer's photo ID (national ID, passport or driving licence) before handing over any alcohol. "
                + "At checkout they gave a date of birth of " + (o.getCustomerDob() == null ? "(none recorded)" : o.getCustomerDob().toString())
                + ". It must match their ID, and they must be " + min + " or over.");
        Paragraph p2 = new Paragraph("If they cannot show valid ID, or look intoxicated, do not hand the order over. Contact a manager.");
        p2.addClassName("muted");
        Checkbox sure = new Checkbox("I checked a valid photo ID and the customer is " + min + " or over");
        d.add(new Div(p1, p2, sure));
        Button confirm = new Button("Confirm handover", e -> {
            if (!sure.getValue()) {
                Notification.show("Tick the box once you have checked their ID.", 3000, Notification.Position.MIDDLE);
                return;
            }
            d.close();
            doAdvance(o, st, true);
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }

    private void doAdvance(CustomerOrder o, FulfilmentStatus st, boolean idChecked) {
        try {
            s.orderService.advanceFulfilment(s.requireAdmin("Orders"), o.getOrderNumber(), st, idChecked);
        } catch (Exception ex) { fail(ex); }
        renderBoard();
    }

    // ------------------------------------------------------------------ history

    private Div historyCard() {
        List<CustomerOrder> all = s.orders.findTop200ByOrderByCreatedAtDesc();
        TextField search = searchField("Search order, customer or email");
        search.setValue(pick(st, "orders.q", ""));
        Div chips = new Div();
        chips.addClassName("filter-chips");
        Div results = new Div();
        search.addValueChangeListener(e -> { st.put("orders.q", e.getValue() == null ? "" : e.getValue().trim()); st.put("orders.page", 0); renderHistory(all, chips, results); });
        Div tools = new Div(search);
        tools.addClassName("admin-tools");
        Div card = card(cardHead("All orders (latest 200)", null), chips, tools, results);
        renderHistory(all, chips, results);
        return card;
    }

    private void renderHistory(List<CustomerOrder> all, Div chips, Div results) {
        Filter filter = Filter.valueOf(pick(st, "orders.status", "ALL"));
        chips.removeAll();
        for (Filter f : Filter.values()) {
            long n = all.stream().filter(f::matches).count();
            chips.add(filterChip(f.label, n, f == filter, () -> { st.put("orders.status", f.name()); st.put("orders.page", 0); renderHistory(all, chips, results); }));
        }
        String q = pick(st, "orders.q", "").toLowerCase(Locale.ROOT);
        List<CustomerOrder> filtered = all.stream()
                .filter(filter::matches)
                .filter(o -> q.isEmpty()
                        || String.valueOf(o.getOrderNumber()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(o.getCustomerName()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(o.getCustomerEmail()).toLowerCase(Locale.ROOT).contains(q))
                .toList();
        shownOrders.set(filtered);

        int pages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageNo = Math.min(pick(st, "orders.page", 0), pages - 1);
        st.put("orders.page", pageNo);
        int from = pageNo * PAGE_SIZE;
        int to = Math.min(filtered.size(), from + PAGE_SIZE);

        results.removeAll();
        if (filtered.isEmpty()) {
            Paragraph none = new Paragraph("No orders match these filters.");
            none.addClassName("muted");
            results.add(none);
            return;
        }
        List<CustomerOrder> page = filtered.subList(from, to);
        Grid<CustomerOrder> g = styledGrid();
        g.addColumn(CustomerOrder::getOrderNumber).setHeader("Order").setAutoWidth(true);
        g.addColumn(CustomerOrder::getCustomerName).setHeader("Customer");
        g.addColumn(o -> o.getFulfilmentType().label()).setHeader("Type").setAutoWidth(true);
        g.addColumn(o -> s.money(o.getTotal())).setHeader("Total").setAutoWidth(true);
        g.addComponentColumn(o -> Ui.statusPill(o.getStatus())).setHeader("Payment").setAutoWidth(true);
        g.addColumn(o -> o.getStatus() == OrderStatus.PAID ? o.getFulfilmentStatus().label(o.getFulfilmentType()) : "").setHeader("Fulfilment");
        g.addColumn(o -> o.getAssignedTo() == null ? "" : o.getAssignedTo()).setHeader("Rider");
        g.addColumn(o -> DATE.format(o.getCreatedAt())).setHeader("Placed").setAutoWidth(true);
        g.addComponentColumn(this::orderActions).setHeader("Manage").setAutoWidth(true);
        g.setItems(page);
        Div gridWrap = new Div(g);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (CustomerOrder o : page) {
            Span number = new Span(o.getOrderNumber());
            number.addClassName("aoc-number");
            Div top = new Div(number, Ui.statusPill(o.getStatus()));
            top.addClassName("aoc-top");
            Span who = new Span(String.valueOf(o.getCustomerName()) + " \u00b7 " + o.getFulfilmentType().label());
            who.addClassName("muted");
            Span total = new Span(s.money(o.getTotal()));
            total.addClassName("aoc-total");
            Div line = new Div(total);
            if (o.getStatus() == OrderStatus.PAID) line.add(new Span(o.getFulfilmentStatus().label(o.getFulfilmentType())));
            if (o.getAssignedTo() != null) {
                Span rider = new Span("Rider: " + o.getAssignedTo());
                rider.addClassName("muted");
                line.add(rider);
            }
            line.addClassName("aoc-line");
            Span placed = new Span(DATE.format(o.getCreatedAt()));
            placed.addClassName("muted");
            Div card = new Div(top, who, line, placed, orderActions(o));
            card.addClassName("admin-order-card");
            cards.add(card);
        }
        results.add(gridWrap, cards, listFooter(from, to, filtered.size(), "order", pageNo, pages,
                n -> { st.put("orders.page", n); renderHistory(all, chips, results); }));
    }

    /** Details, and Cancel for an order that has not been paid. */
    private Component orderActions(CustomerOrder o) {
        Button details = outlined("Details", null, e -> details(o.getOrderNumber()));
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT) return details;
        Button cancel = small("Cancel order", null, e -> {
            try {
                s.orderService.cancelPending(o.getOrderNumber(), s.requireAdmin("Orders").getEmail());
                host.refresh();
                Notification.show("Order cancelled and its stock released");
            } catch (Exception ex) { fail(ex); }
        }, ButtonVariant.LUMO_ERROR);
        Div d = new Div(details, cancel);
        d.addClassName("row-actions");
        return d;
    }

    private void details(String orderNumber) {
        CustomerOrder o = s.orderService.findWithItems(orderNumber).orElse(null);
        if (o == null) { Notification.show("Order not found."); return; }
        Dialog d = new Dialog();
        d.setHeaderTitle("Order " + o.getOrderNumber());
        VerticalLayout v = new VerticalLayout(
                new Paragraph(o.getCustomerName() + " · " + o.getCustomerEmail()),
                new Paragraph("+" + o.getContactPhone() + " · " + o.getFulfilmentType().label()));
        if (o.getFulfilmentType() == FulfilmentType.DELIVERY) v.add(new Paragraph(o.getDeliveryAddress() + ", " + o.getDeliveryArea()));
        if (o.getNotes() != null) v.add(new Paragraph("Note: " + o.getNotes()));
        if (o.getAssignedTo() != null)
            v.add(new Paragraph("Rider: " + o.getAssignedTo() + (o.getDeliveryNote() == null ? "" : " · Note: " + o.getDeliveryNote())));
        v.add(new Paragraph("Date of birth given: " + (o.getCustomerDob() == null ? "none" : o.getCustomerDob().toString())
                + " · ID check: " + (o.getIdCheckedAt() == null ? "not yet" : DATE.format(o.getIdCheckedAt()) + " by " + o.getIdCheckedBy())));
        for (OrderItem i : o.getItems())
            v.add(new Paragraph(i.getQuantity() + " × " + i.getItemName() + " — " + s.money(i.getLineTotal())));
        v.add(new Paragraph("Subtotal " + s.money(o.getSubtotal()) + " · Delivery " + s.money(o.getDeliveryFee())),
                new H3("Total: " + s.money(o.getTotal())), Ui.statusPill(o.getStatus()));
        d.add(v);
        d.getFooter().add(new Button("Close", e -> d.close()));
        d.open();
    }

    // ------------------------------------------------------------------ auto refresh while the panel is on screen

    @Override
    protected void onAttach(AttachEvent event) {
        if (pollRegistration != null) return;
        pollUi = event.getUI();
        pollUi.setPollInterval(POLL_MS);
        pollRegistration = pollUi.addPollListener(e -> renderBoard());
    }

    @Override
    protected void onDetach(DetachEvent event) {
        if (pollRegistration != null) { pollRegistration.remove(); pollRegistration = null; }
        if (pollUi != null) { pollUi.setPollInterval(-1); pollUi = null; }
    }
}
