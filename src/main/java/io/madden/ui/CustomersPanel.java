package io.madden.ui;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.Component;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import io.madden.auth.Customer;
import io.madden.auth.CustomerService;

import static io.madden.ui.AdminUi.*;

/** People who have signed in: find them, see what they have bought, and block or unblock them. */
class CustomersPanel extends Div {

    private enum StatusFilter {
        ALL("All"), ACTIVE("Active"), BLOCKED("Blocked");
        private final String label;
        StatusFilter(String label) { this.label = label; }
        boolean matches(CustomerService.Row r) {
            return switch (this) { case ALL -> true; case ACTIVE -> !r.customer().isBlocked(); case BLOCKED -> r.customer().isBlocked(); };
        }
    }

    private final AdminServices s;
    private final PanelHost host;
    private final Map<String, Object> st;

    CustomersPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        this.st = host.state();
        addClassName("admin-panel");

        List<CustomerService.Row> all = s.customers.list(s.requireAdmin("Customers"), "");
        AtomicReference<List<CustomerService.Row>> shown = new AtomicReference<>(List.of());

        host.headerAction(csvButton("Export CSV", "customers.csv", () -> {
            StringBuilder sb = new StringBuilder("Name,Email,Phone,Date of birth,Orders,Spent (KES),Last seen,Status\n");
            for (CustomerService.Row r : shown.get()) {
                Customer c = r.customer();
                sb.append(csvCell(c.getFullName())).append(',').append(csvCell(c.getEmail())).append(',')
                  .append(csvCell(c.getPhone() == null ? "" : "+" + c.getPhone())).append(',')
                  .append(c.getDateOfBirth() == null ? "" : c.getDateOfBirth()).append(',').append(r.orders()).append(',').append(r.spent()).append(',')
                  .append(csvCell(c.getLastLoginAt() == null ? "" : DATE.format(c.getLastLoginAt()))).append(',')
                  .append(c.isBlocked() ? "Blocked" : "Active").append('\n');
            }
            return sb.toString();
        }));

        Div note = callout("Customers appear after their first Google sign-in. A blocked customer cannot sign in or place orders, "
                + "and their existing sessions are refused at checkout. Spend counts paid orders only.");
        TextField search = searchField("Search name, email or phone");
        search.setValue(pick(st, "customers.q", ""));
        Div chips = new Div();
        chips.addClassName("filter-chips");
        Div results = new Div();
        Runnable render = () -> renderList(all, chips, results, shown);
        search.addValueChangeListener(e -> { st.put("customers.q", e.getValue() == null ? "" : e.getValue().trim()); st.put("customers.page", 0); render.run(); });
        Div tools = new Div(search);
        tools.addClassName("admin-tools");
        add(note, card(tools, chips, results));
        render.run();
    }

    private void renderList(List<CustomerService.Row> all, Div chips, Div results, AtomicReference<List<CustomerService.Row>> shown) {
        StatusFilter status = StatusFilter.valueOf(pick(st, "customers.status", "ALL"));
        chips.removeAll();
        for (StatusFilter f : StatusFilter.values()) {
            long n = all.stream().filter(f::matches).count();
            chips.add(filterChip(f.label, n, f == status, () -> { st.put("customers.status", f.name()); st.put("customers.page", 0); renderList(all, chips, results, shown); }));
        }
        String q = pick(st, "customers.q", "").toLowerCase(Locale.ROOT);
        List<CustomerService.Row> filtered = all.stream()
                .filter(status::matches)
                .filter(r -> q.isEmpty()
                        || String.valueOf(r.customer().getFullName()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(r.customer().getEmail()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(r.customer().getPhone()).contains(q))
                .toList();
        shown.set(filtered);

        int pages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageNo = Math.min(pick(st, "customers.page", 0), pages - 1);
        st.put("customers.page", pageNo);
        int from = pageNo * PAGE_SIZE;
        int to = Math.min(filtered.size(), from + PAGE_SIZE);

        results.removeAll();
        if (filtered.isEmpty()) {
            Paragraph none = new Paragraph("No customers match these filters.");
            none.addClassName("muted");
            results.add(none);
            return;
        }
        List<CustomerService.Row> page = filtered.subList(from, to);
        Grid<CustomerService.Row> g = styledGrid();
        g.addColumn(r -> r.customer().getFullName() == null ? "" : r.customer().getFullName()).setHeader("Name").setFlexGrow(1);
        g.addColumn(r -> r.customer().getEmail()).setHeader("Email").setFlexGrow(1);
        g.addColumn(r -> r.customer().getPhone() == null ? "—" : "+" + r.customer().getPhone()).setHeader("Phone").setAutoWidth(true);
        g.addColumn(r -> r.customer().getDateOfBirth() == null ? "—" : r.customer().getDateOfBirth().toString()).setHeader("Date of birth").setAutoWidth(true);
        g.addColumn(CustomerService.Row::orders).setHeader("Orders").setAutoWidth(true);
        g.addColumn(r -> s.money(r.spent())).setHeader("Spent").setAutoWidth(true);
        g.addColumn(r -> lastSeen(r.customer())).setHeader("Last seen").setAutoWidth(true);
        g.addComponentColumn(r -> r.customer().isBlocked() ? pill("Blocked", "pill-red") : pill("Active", "pill-green")).setHeader("Status").setAutoWidth(true);
        g.addComponentColumn(r -> blockButton(r.customer())).setHeader("").setAutoWidth(true);
        g.setPartNameGenerator(r -> r.customer().isBlocked() ? "blocked-row" : null);
        g.setItems(page);
        Div gridWrap = new Div(g);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (CustomerService.Row r : page) {
            Customer c = r.customer();
            Span name = new Span(c.getFullName() == null || c.getFullName().isBlank() ? c.getEmail() : c.getFullName());
            name.addClassName("aoc-number");
            Div top = new Div(name, c.isBlocked() ? pill("Blocked", "pill-red") : pill("Active", "pill-green"));
            top.addClassName("aoc-top");
            Span contact = new Span(c.getEmail() + (c.getPhone() == null ? "" : " \u00b7 +" + c.getPhone()));
            contact.addClassName("muted");
            Div line = new Div(new Span(r.orders() + " order" + (r.orders() == 1 ? "" : "s")), new Span(s.money(r.spent())));
            line.addClassName("aoc-line");
            Span seen = new Span("Last seen " + lastSeen(c));
            seen.addClassName("muted");
            Div card = new Div(top, contact, line, seen, blockButton(c));
            card.addClassName("admin-order-card");
            cards.add(card);
        }
        results.add(gridWrap, cards, listFooter(from, to, filtered.size(), "customer", pageNo, pages,
                n -> { st.put("customers.page", n); renderList(all, chips, results, shown); }));
    }

    private static String lastSeen(Customer c) { return c.getLastLoginAt() == null ? "\u2014" : DATE.format(c.getLastLoginAt()); }

    private Component blockButton(Customer c) {
        return c.isBlocked()
                ? small("Unblock", null, e -> {
                    try {
                        s.customers.setBlocked(s.requireAdmin("Customers"), c.getId(), false, null);
                        host.refresh();
                        Notification.show("Customer unblocked");
                    } catch (Exception ex) { fail(ex); }
                })
                : small("Block", null, e -> blockDialog(s, host, c), ButtonVariant.LUMO_ERROR);
    }

    private static void blockDialog(AdminServices s, PanelHost host, Customer c) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Block " + (c.getFullName() == null ? c.getEmail() : c.getFullName()) + "?");
        TextField reason = new TextField("Reason (kept for your records)");
        reason.setWidthFull();
        reason.setMaxLength(300);
        d.add(new Div(new Paragraph("They will not be able to sign in or order until you unblock them."), reason));
        Button confirm = new Button("Block customer", e -> {
            try {
                s.customers.setBlocked(s.requireAdmin("Customers"), c.getId(), true, reason.getValue());
                d.close();
                host.refresh();
                Notification.show("Customer blocked");
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }
}
