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
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import io.madden.auth.AdminAccount;
import io.madden.catalog.Category;

import java.util.List;
import java.util.Map;

import static io.madden.ui.AdminUi.*;

/** Product categories: add, rename, reorder and delete (moving their products if needed). */
class CategoriesPanel extends Div {

    private final AdminServices s;
    private final PanelHost host;

    CategoriesPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        addClassName("admin-panel");
        Paragraph note = new Paragraph("Categories appear as tabs on the shop, in this order. Renaming keeps every product in place. "
                + "A category that still has products can only be deleted by moving them to another category.");
        note.addClassName("muted");
        Map<Long, Long> counts = s.categories.itemCounts();
        List<Category> list = s.categories.all();

        Grid<Category> g = styledGrid();
        g.addColumn(Category::getName).setHeader("Category").setFlexGrow(1);
        g.addColumn(Category::getCode).setHeader("Code");
        g.addColumn(c -> counts.getOrDefault(c.getId(), 0L)).setHeader("Products").setAutoWidth(true);
        g.addComponentColumn(c -> {
            int i = list.indexOf(c);
            Button up = new Button(VaadinIcon.ARROW_UP.create(), e -> move(c, -1));
            Button down = new Button(VaadinIcon.ARROW_DOWN.create(), e -> move(c, 1));
            up.setEnabled(i > 0);
            down.setEnabled(i < list.size() - 1);
            up.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            down.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            up.getElement().setAttribute("aria-label", "Move " + c.getName() + " up");
            down.getElement().setAttribute("aria-label", "Move " + c.getName() + " down");
            HorizontalLayout h = new HorizontalLayout(up, down);
            h.setSpacing(false);
            return h;
        }).setHeader("Order").setAutoWidth(true);
        g.addComponentColumn(c -> row(
                small("Rename", VaadinIcon.EDIT, e -> dialog(c)),
                small("Delete", VaadinIcon.TRASH, e -> deleteDialog(c, counts.getOrDefault(c.getId(), 0L), list), ButtonVariant.LUMO_ERROR)
        )).setHeader("Actions").setAutoWidth(true);
        g.setItems(list);

        Div tools = new Div(primary("Add category", VaadinIcon.PLUS, e -> dialog(null)));
        tools.addClassName("admin-tools");
        add(card(note, tools, g));
    }

    private void move(Category c, int direction) {
        try {
            s.categories.move(s.requireAdmin("Categories"), c.getId(), direction);
            host.refresh();
        } catch (Exception ex) { fail(ex); }
    }

    private void dialog(Category existing) {
        Dialog d = new Dialog();
        d.setHeaderTitle(existing == null ? "Add category" : "Rename category");
        TextField name = new TextField("Category name");
        name.setWidthFull();
        name.setMaxLength(64);
        if (existing != null) name.setValue(existing.getName());
        d.add(name);
        Button save = primary("Save", VaadinIcon.CHECK, e -> {
            try {
                AdminAccount me = s.requireAdmin("Categories");
                if (existing == null) s.categories.create(me, name.getValue());
                else s.categories.rename(me, existing.getId(), name.getValue());
                d.close();
                host.refresh();
                Notification.show("Category saved");
            } catch (Exception ex) { fail(ex); }
        });
        d.getFooter().add(new Button("Cancel", e -> d.close()), save);
        d.open();
    }

    private void deleteDialog(Category c, long productCount, List<Category> all) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delete \"" + c.getName() + "\"?");
        ComboBox<Category> moveTo = new ComboBox<>("Move its products to");
        moveTo.setItems(all.stream().filter(o -> !o.getId().equals(c.getId())).toList());
        moveTo.setItemLabelGenerator(Category::getName);
        moveTo.setWidthFull();
        if (productCount > 0) {
            d.add(new Paragraph(productCount + " product(s) use this category. Choose where they should go; this cannot be undone."), moveTo);
        } else {
            d.add(new Paragraph("No products use this category. This cannot be undone."));
        }
        Button confirm = new Button("Delete category", e -> {
            try {
                if (productCount > 0 && moveTo.isEmpty()) throw new IllegalArgumentException("Choose a category to move the products to.");
                s.categories.delete(s.requireAdmin("Categories"), c.getId(), moveTo.isEmpty() ? null : moveTo.getValue().getId());
                d.close();
                host.refresh();
                Notification.show("Category deleted");
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }
}
