package io.madden.ui;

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

    CustomersPanel(AdminServices s, PanelHost host) {
        addClassName("admin-panel");
        Paragraph note = new Paragraph("Customers appear after their first Google sign-in. A blocked customer cannot sign in or place orders, "
                + "and their existing sessions are refused at checkout. Spend counts paid orders only.");
        note.addClassName("muted");

        TextField search = searchField("Search name, email or phone");
        Grid<CustomerService.Row> g = styledGrid();
        Runnable load = () -> g.setItems(s.customers.list(s.requireAdmin("Customers"), search.getValue()));
        search.addValueChangeListener(e -> load.run());

        g.addColumn(r -> r.customer().getFullName() == null ? "" : r.customer().getFullName()).setHeader("Name").setFlexGrow(1);
        g.addColumn(r -> r.customer().getEmail()).setHeader("Email").setFlexGrow(1);
        g.addColumn(r -> r.customer().getPhone() == null ? "—" : "+" + r.customer().getPhone()).setHeader("Phone").setAutoWidth(true);
        g.addColumn(r -> r.customer().getDateOfBirth() == null ? "—" : r.customer().getDateOfBirth().toString()).setHeader("Date of birth").setAutoWidth(true);
        g.addColumn(CustomerService.Row::orders).setHeader("Orders").setAutoWidth(true);
        g.addColumn(r -> s.money(r.spent())).setHeader("Spent").setAutoWidth(true);
        g.addColumn(r -> DATE.format(r.customer().getLastLoginAt())).setHeader("Last seen").setAutoWidth(true);
        g.addComponentColumn(r -> r.customer().isBlocked() ? pill("Blocked", "pill-red") : pill("Active", "pill-green")).setHeader("Status").setAutoWidth(true);
        g.addComponentColumn(r -> {
            Customer c = r.customer();
            return c.isBlocked()
                    ? small("Unblock", null, e -> {
                        try {
                            s.customers.setBlocked(s.requireAdmin("Customers"), c.getId(), false, null);
                            host.refresh();
                            Notification.show("Customer unblocked");
                        } catch (Exception ex) { fail(ex); }
                    })
                    : small("Block", null, e -> blockDialog(s, host, c), ButtonVariant.LUMO_ERROR);
        }).setHeader("").setAutoWidth(true);
        g.setPartNameGenerator(r -> r.customer().isBlocked() ? "blocked-row" : null);
        load.run();

        Div tools = new Div(search);
        tools.addClassName("admin-tools");
        add(card(note, tools, g));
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
