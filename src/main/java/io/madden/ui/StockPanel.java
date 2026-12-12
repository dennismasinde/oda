package io.madden.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import io.madden.auth.AdminAccount;
import io.madden.catalog.Product;
import io.madden.inventory.MovementType;
import io.madden.inventory.StockMovement;

import java.util.List;

import static io.madden.ui.AdminUi.*;

/** Stock on the shelf: receive deliveries, correct counts, write off breakage, and the log of every change. */
class StockPanel extends Div {

    StockPanel(AdminServices s, PanelHost host) {
        addClassName("admin-panel");
        Paragraph note = new Paragraph("Online orders reserve stock when they are placed and give it back if they are cancelled or expire unpaid. "
                + "A product shows as out of stock at 0. You are warned once when a product reaches its reorder level. Every change is logged below.");
        note.addClassName("muted");

        List<Product> all = s.products.all();
        Grid<Product> g = styledGrid();
        g.addComponentColumn(AdminUi::productCell).setHeader("Product").setFlexGrow(1);
        g.addComponentColumn(p -> p.getStock() <= 0 ? pill("0", "pill-red")
                : pill(String.valueOf(p.getStock()), p.lowStock() ? "pill-amber" : "pill-green")).setHeader("On hand").setAutoWidth(true);
        g.addColumn(Product::getLowStockThreshold).setHeader("Reorder at").setAutoWidth(true);
        g.addComponentColumn(p -> {
            IntegerField qty = new IntegerField();
            qty.setWidth("100px");
            qty.setMin(1);
            qty.setPlaceholder("+ qty");
            Button add = new Button("Receive", e -> {
                try {
                    AdminAccount me = s.requireAdmin("Stock");
                    if (qty.getValue() == null || qty.getValue() < 1) throw new IllegalArgumentException("Enter how many arrived, at least 1.");
                    s.inventory.add(p.getId(), qty.getValue(), MovementType.RESTOCK, null, me.getEmail(), "Delivery received");
                    host.refresh();
                    Notification.show("Stock added");
                } catch (Exception ex) { fail(ex); }
            });
            add.addThemeVariants(ButtonVariant.LUMO_SMALL);
            HorizontalLayout row = new HorizontalLayout(qty, add);
            row.setAlignItems(FlexComponent.Alignment.CENTER);
            return row;
        }).setHeader("Delivery");
        g.addComponentColumn(p -> {
            NumberField qty = new NumberField();
            qty.setWidth("100px");
            qty.setMin(0);
            qty.setStep(1);
            qty.setValue((double) Math.max(0, p.getStock()));
            Button set = new Button("Set count", e -> {
                try {
                    AdminAccount me = s.requireAdmin("Stock");
                    if (qty.getValue() == null || qty.getValue() < 0 || qty.getValue() % 1 != 0)
                        throw new IllegalArgumentException("Enter a whole, non-negative number.");
                    s.inventory.setOnHand(p.getId(), qty.getValue().intValue(), me.getEmail(), "Counted by hand");
                    host.refresh();
                    Notification.show("Stock updated");
                } catch (Exception ex) { fail(ex); }
            });
            set.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            HorizontalLayout row = new HorizontalLayout(qty, set);
            row.setAlignItems(FlexComponent.Alignment.CENTER);
            return row;
        }).setHeader("Stock count");
        g.addComponentColumn(p -> small("Write off", null, e -> writeOff(s, host, p), ButtonVariant.LUMO_ERROR)).setHeader("").setAutoWidth(true);
        var data = g.setItems(all);

        TextField search = searchField("Search products");
        Checkbox lowOnly = new Checkbox("Low or out of stock only");
        Runnable filter = () -> {
            String q = search.getValue() == null ? "" : search.getValue().trim().toLowerCase();
            data.setFilter(p -> (q.isEmpty() || p.getName().toLowerCase().contains(q)
                    || (p.getBrand() != null && p.getBrand().toLowerCase().contains(q)))
                    && (!lowOnly.getValue() || p.lowStock()));
        };
        search.addValueChangeListener(e -> filter.run());
        lowOnly.addValueChangeListener(e -> filter.run());
        Div tools = new Div(search, lowOnly);
        tools.addClassName("admin-tools");

        Grid<StockMovement> log = styledGrid();
        log.addColumn(m -> DATE.format(m.getCreatedAt())).setHeader("When").setAutoWidth(true);
        log.addColumn(StockMovement::getItemName).setHeader("Product").setFlexGrow(1);
        log.addColumn(m -> m.getType().label()).setHeader("What happened");
        log.addColumn(m -> (m.getDelta() > 0 ? "+" : "") + m.getDelta()).setHeader("Change").setAutoWidth(true);
        log.addColumn(StockMovement::getBalanceAfter).setHeader("Left").setAutoWidth(true);
        log.addColumn(m -> m.getReference() == null ? "" : m.getReference()).setHeader("Reference");
        log.addColumn(m -> m.getNote() == null ? "" : m.getNote()).setHeader("Note");
        log.addColumn(m -> m.getActor() == null ? "" : m.getActor()).setHeader("By");
        log.setItems(s.inventory.recent());
        Paragraph logNote = new Paragraph("Showing the latest 300 changes.");
        logNote.addClassName("muted");

        add(card(note, tools, g), card(cardHead("Stock log", null), logNote, log));
    }

    private static void writeOff(AdminServices s, PanelHost host, Product p) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Write off \"" + p.getName() + "\"");
        IntegerField qty = new IntegerField("How many");
        qty.setMin(1);
        qty.setValue(1);
        qty.setStepButtonsVisible(true);
        TextField why = new TextField("Reason (breakage, expired, stolen...)");
        why.setWidthFull();
        why.setMaxLength(200);
        d.add(new Div(qty, why));
        Button confirm = new Button("Write off", e -> {
            try {
                AdminAccount me = s.requireAdmin("Stock");
                s.inventory.writeOff(p.getId(), qty.getValue() == null ? 0 : qty.getValue(), me.getEmail(), why.getValue());
                d.close();
                host.refresh();
                Notification.show("Stock written off");
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }
}
