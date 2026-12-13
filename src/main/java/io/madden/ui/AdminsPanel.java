package io.madden.ui;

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
        Paragraph who = new Paragraph("Signed in as " + me.getEmail() + " · " + me.getRole().label());
        who.addClassName("muted");
        Div top = card(who);

        if (me.getRole() == AdminRole.SUPER_ADMIN) {
            EmailField email = new EmailField("Google account email");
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
            Paragraph help = new Paragraph(ROLE_HELP);
            help.addClassName("muted");
            top.add(form, help);
        }

        Grid<AdminAccount> g = styledGrid();
        g.addColumn(AdminAccount::getEmail).setHeader("Email").setFlexGrow(1);
        g.addColumn(a -> a.getRole().label()).setHeader("Role");
        g.addComponentColumn(a -> a.isEnabled() ? pill("Enabled", "pill-green") : pill("Disabled", "pill-grey")).setHeader("Status");
        g.addColumn(a -> a.getLastLoginAt() == null ? "Never" : DATE.format(a.getLastLoginAt())).setHeader("Last login");
        if (me.getRole() == AdminRole.SUPER_ADMIN) {
            g.addComponentColumn(a -> {
                boolean self = a.getId().equals(me.getId());
                Button role = small("Change role", VaadinIcon.EDIT, e -> changeRole(a));
                Button toggle = small(a.isEnabled() ? "Disable" : "Enable", null, e -> {
                    try {
                        s.access.setEnabled(s.requireAdmin("Administrators"), a.getId(), !a.isEnabled());
                        host.refresh();
                    } catch (Exception ex) { fail(ex); }
                });
                Button delete = small("Delete", VaadinIcon.TRASH, e -> delete(a), ButtonVariant.LUMO_ERROR);
                for (Button b : List.of(role, toggle, delete)) b.setEnabled(!self);   // you can't change, disable or delete yourself
                return row(role, toggle, delete);
            }).setHeader("Manage").setAutoWidth(true);
        }
        g.setItems(s.admins.findAllByOrderByEmailAsc());
        add(top, card(g));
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
