package io.madden.ui;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import io.madden.auth.AdminAccount;
import io.madden.auth.AdminRole;

import java.util.List;

import static io.madden.ui.AdminUi.*;

/** Staff accounts: who may use the admin area, and with which role. Only a super admin can change anything here. */
class AdminsPanel extends Div {

    private static final String ROLE_HELP = "Super admin: everything, including staff accounts. Admin: products, stock, orders, customers and reports. "
            + "Inventory manager: products, categories and stock. Order manager: packing, dispatch and handing orders over (with the ID check). Delivery: sees only the orders assigned to them and records whether each delivery succeeded (with the ID check). "
            + "Staff sign in with the Google account whose email you add here; changes apply on their next click.";

    private final AdminServices s;
    private final PanelHost host;

    AdminsPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        addClassName("admin-panel");
        AdminAccount me = s.auth.currentAdmin().orElseThrow();
        boolean owner = me.getRole() == AdminRole.SUPER_ADMIN;
        add(callout("Signed in as " + me.getEmail() + " \u00b7 " + me.getRole().label()));

        if (owner) {
            EmailField email = new EmailField("Google account email");
            email.setPlaceholder("e.g. name@company.com");
            ComboBox<AdminRole> role = new ComboBox<>("Role");
            role.setItems(AdminRole.ADMIN, AdminRole.INVENTORY_MANAGER, AdminRole.ORDER_MANAGER, AdminRole.DELIVERY);
            role.setItemLabelGenerator(AdminRole::label);
            role.setValue(AdminRole.ADMIN);
            Button invite = primary("Add staff member", VaadinIcon.PLUS, e -> {
                try {
                    s.access.invite(s.requireAdmin("Administrators"), email.getValue(), role.getValue());
                    Notification.show("Staff member added");
                    host.refresh();
                } catch (Exception ex) { fail(ex); }
            });
            HorizontalLayout form = new HorizontalLayout(email, role, invite);
            form.setAlignItems(FlexComponent.Alignment.END);
            form.setWidthFull();
            Paragraph sub = new Paragraph("Grant store management permissions to a team member.");
            sub.addClassName("muted");
            Paragraph help = new Paragraph(ROLE_HELP);
            help.addClassName("muted");
            add(card(cardHead("Add new staff member", null), sub, form, help));
        }

        List<AdminAccount> list = s.admins.findAllByOrderByEmailAsc();
        Grid<AdminAccount> g = styledGrid();
        g.addComponentColumn(a -> emailCell(a, me)).setHeader("Email").setFlexGrow(1);
        g.addComponentColumn(AdminsPanel::roleTag).setHeader("Role").setAutoWidth(true);
        g.addComponentColumn(a -> a.isEnabled() ? pill("Enabled", "pill-green") : pill("Disabled", "pill-grey")).setHeader("Status");
        g.addColumn(a -> a.getLastLoginAt() == null ? "Never" : DATE.format(a.getLastLoginAt())).setHeader("Last login");
        if (owner) g.addComponentColumn(a -> actions(a, me)).setHeader("Manage").setAutoWidth(true);
        g.setItems(list);
        Div gridWrap = new Div(g);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (AdminAccount a : list) {
            Div top = new Div(emailCell(a, me), a.isEnabled() ? pill("Enabled", "pill-green") : pill("Disabled", "pill-grey"));
            top.addClassName("aoc-top");
            Span login = new Span("Last login: " + (a.getLastLoginAt() == null ? "never" : DATE.format(a.getLastLoginAt())));
            login.addClassName("muted");
            Div card = new Div(top, roleTag(a), login);
            if (owner) card.add(actions(a, me));
            card.addClassName("admin-order-card");
            cards.add(card);
        }
        add(card(gridWrap, cards));
    }

    private static Component emailCell(AdminAccount a, AdminAccount me) {
        Div d = new Div(new Span(a.getEmail()));
        d.addClassName("email-cell");
        if (a.getId().equals(me.getId())) {
            Span you = new Span("You");
            you.addClassName("you-badge");
            d.add(you);
        }
        return d;
    }

    private static Span roleTag(AdminAccount a) {
        Span t = new Span(a.getRole().label());
        t.addClassName("role-tag");
        return t;
    }

    /** Change role, Disable and Delete. For your own row they are replaced by a short note: you can't change yourself. */
    private Component actions(AdminAccount a, AdminAccount me) {
        if (a.getId().equals(me.getId())) {
            Span note = new Span("This is you");
            note.addClassName("muted");
            return note;
        }
        Button role = outlined("Change role", VaadinIcon.EDIT, e -> changeRole(a));
        Button toggle = outlined(a.isEnabled() ? "Disable" : "Enable", null, e -> {
            try {
                s.access.setEnabled(s.requireAdmin("Administrators"), a.getId(), !a.isEnabled());
                host.refresh();
            } catch (Exception ex) { fail(ex); }
        });
        Button delete = small("Delete", VaadinIcon.TRASH, e -> delete(a), ButtonVariant.LUMO_ERROR);
        Div d = new Div(role, toggle, delete);
        d.addClassName("row-actions");
        return d;
    }

    private void changeRole(AdminAccount target) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Change role: " + target.getEmail());
        ComboBox<AdminRole> role = new ComboBox<>("Role");
        role.setItems(AdminRole.values());
        role.setItemLabelGenerator(AdminRole::label);
        role.setValue(target.getRole());
        role.setWidthFull();
        Paragraph help = new Paragraph(ROLE_HELP);
        help.addClassName("muted");
        d.add(role, help);
        Button save = primary("Save role", VaadinIcon.CHECK, e -> {
            try {
                s.access.changeRole(s.requireAdmin("Administrators"), target.getId(), role.getValue());
                d.close();
                host.refresh();
                Notification.show("Role updated");
            } catch (Exception ex) { fail(ex); }
        });
        d.getFooter().add(new Button("Cancel", e -> d.close()), save);
        d.open();
    }

    private void delete(AdminAccount target) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delete " + target.getEmail() + "?");
        d.add(new Paragraph("This removes the account permanently and they lose access immediately. "
                + "Orders and sales they handled are kept. To keep the account but block access, use Disable instead."));
        Button confirm = new Button("Delete permanently", e -> {
            try {
                s.access.delete(s.requireAdmin("Administrators"), target.getId());
                d.close();
                host.refresh();
                Notification.show("Account deleted");
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }
}
