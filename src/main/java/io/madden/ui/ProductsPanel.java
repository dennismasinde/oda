package io.madden.ui;

import com.vaadin.flow.component.Component;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Locale;
import java.util.Comparator;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.receivers.MultiFileMemoryBuffer;
import io.madden.auth.AdminAccount;
import io.madden.catalog.Category;
import io.madden.catalog.Product;
import io.madden.catalog.ProductService;

import java.math.BigDecimal;
import java.util.List;

import static io.madden.ui.AdminUi.*;

/** The catalogue: create, edit, publish and delete products. Stock is changed on the Stock tab, not here. */
class ProductsPanel extends Div {

    private final AdminServices s;
    private final PanelHost host;

    private enum StatusFilter {
        ALL("All"), PUBLISHED("Published"), DRAFTS("Drafts");
        private final String label;
        StatusFilter(String label) { this.label = label; }
        boolean matches(Product p) {
            return switch (this) { case ALL -> true; case PUBLISHED -> p.isActive(); case DRAFTS -> !p.isActive(); };
        }
    }

    private enum StockFilter {
        IN("In stock"), LOW("Low stock"), OUT("Out of stock");
        private final String label;
        StockFilter(String label) { this.label = label; }
        boolean matches(Product p) {
            int n = p.getStock();
            return switch (this) { case IN -> n > 0 && !p.lowStock(); case LOW -> n > 0 && p.lowStock(); case OUT -> n <= 0; };
        }
    }

    private final Map<String, Object> st;

    ProductsPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        this.st = host.state();
        addClassName("admin-panel");

        List<Product> all = s.products.all();
        AtomicReference<List<Product>> shown = new AtomicReference<>(List.of());

        host.headerAction(primary("Add product", VaadinIcon.PLUS, e -> dialog(null)));
        host.headerAction(csvButton("Export CSV", "products.csv", () -> {
            StringBuilder sb = new StringBuilder("Name,Brand,SKU,Category,Size (ml),ABV (%),Price (KES),Stock,Status\n");
            for (Product p : shown.get())
                sb.append(csvCell(p.getName())).append(',').append(csvCell(p.getBrand())).append(',').append(csvCell(p.getSku())).append(',')
                  .append(csvCell(p.getCategory().label())).append(',').append(p.getVolumeMl() == null ? "" : p.getVolumeMl()).append(',')
                  .append(p.getAbv() == null ? "" : p.getAbv()).append(',').append(p.getPrice()).append(',').append(p.getStock()).append(',')
                  .append(p.isActive() ? "Published" : "Draft").append('\n');
            return sb.toString();
        }));

        TextField search = searchField("Search products, brands, category or SKU");
        search.setValue(pick(st, "products.q", ""));
        Select<String> category = filterSelect("All categories",
                all.stream().map(p -> p.getCategory().label()).distinct().sorted().toList(), pick(st, "products.cat", (String) null));
        Select<String> brand = filterSelect("All brands",
                all.stream().map(Product::getBrand).filter(b -> b != null && !b.isBlank()).distinct().sorted().toList(), pick(st, "products.brand", (String) null));
        Div chips = new Div();
        chips.addClassName("filter-chips");
        Div results = new Div();
        Runnable render = () -> renderList(all, chips, results, shown);

        search.addValueChangeListener(e -> { st.put("products.q", e.getValue() == null ? "" : e.getValue().trim()); st.put("products.page", 0); render.run(); });
        category.addValueChangeListener(e -> { st.put("products.cat", isAllOption(e.getValue()) ? null : e.getValue()); st.put("products.page", 0); render.run(); });
        brand.addValueChangeListener(e -> { st.put("products.brand", isAllOption(e.getValue()) ? null : e.getValue()); st.put("products.page", 0); render.run(); });

        Div tools = new Div(search, category, brand);
        tools.addClassName("admin-tools");
        add(card(tools, chips, results));
        render.run();
    }

    private void renderList(List<Product> all, Div chips, Div results, AtomicReference<List<Product>> shown) {
        StatusFilter status = StatusFilter.valueOf(pick(st, "products.status", "ALL"));
        String stockName = pick(st, "products.stock", (String) null);
        StockFilter stock = stockName == null ? null : StockFilter.valueOf(stockName);

        chips.removeAll();
        for (StatusFilter f : StatusFilter.values()) {
            long n = all.stream().filter(f::matches).count();
            chips.add(filterChip(f.label, n, f == status, () -> { st.put("products.status", f.name()); st.put("products.page", 0); renderList(all, chips, results, shown); }));
        }
        Span divider = new Span();
        divider.addClassName("chip-divider");
        chips.add(divider);
        for (StockFilter f : StockFilter.values()) {
            long n = all.stream().filter(f::matches).count();
            chips.add(filterChip(f.label, n, f == stock, () -> {
                st.put("products.stock", f == stock ? null : f.name());   // clicking the open one clears it
                st.put("products.page", 0);
                renderList(all, chips, results, shown);
            }));
        }

        String q = pick(st, "products.q", "").toLowerCase(Locale.ROOT);
        String cat = pick(st, "products.cat", (String) null);
        String br = pick(st, "products.brand", (String) null);
        List<Product> filtered = all.stream()
                .filter(status::matches)
                .filter(p -> stock == null || stock.matches(p))
                .filter(p -> cat == null || cat.equals(p.getCategory().label()))
                .filter(p -> br == null || br.equals(p.getBrand()))
                .filter(p -> q.isEmpty() || p.getName().toLowerCase(Locale.ROOT).contains(q)
                        || (p.getBrand() != null && p.getBrand().toLowerCase(Locale.ROOT).contains(q))
                        || (p.getSku() != null && p.getSku().toLowerCase(Locale.ROOT).contains(q))
                        || p.getCategory().label().toLowerCase(Locale.ROOT).contains(q))
                .sorted(Comparator.comparing(Product::getId).reversed())   // newest first
                .toList();
        shown.set(filtered);

        int pages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageNo = Math.min(pick(st, "products.page", 0), pages - 1);
        st.put("products.page", pageNo);
        int from = pageNo * PAGE_SIZE;
        int to = Math.min(filtered.size(), from + PAGE_SIZE);

        results.removeAll();
        if (filtered.isEmpty()) {
            Paragraph none = new Paragraph("No products match these filters.");
            none.addClassName("muted");
            results.add(none);
            return;
        }
        List<Product> page = filtered.subList(from, to);
        Grid<Product> g = styledGrid();
        g.addComponentColumn(AdminUi::thumb).setHeader("").setAutoWidth(true).setFlexGrow(0);
        g.addComponentColumn(p -> {
            Span name = new Span(p.getName());
            name.addClassName("low-name");
            Span spec = new Span(p.specLine());
            spec.addClassName("muted");
            return new Div(name, new Div(spec));
        }).setHeader("Product").setFlexGrow(1);
        g.addColumn(p -> p.getCategory().label()).setHeader("Category");
        g.addColumn(p -> s.money(p.getPrice())).setHeader("Price").setAutoWidth(true);
        g.addComponentColumn(ProductsPanel::stockPill).setHeader("Stock").setAutoWidth(true);
        g.addComponentColumn(p -> p.isActive() ? pill("Published", "pill-green") : pill("Draft", "pill-grey")).setHeader("Status").setAutoWidth(true);
        g.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true);
        g.setItems(page);
        Div gridWrap = new Div(g);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (Product p : page) {
            Span name = new Span(p.getName());
            name.addClassName("apc-name");
            Div top = new Div(name, p.isActive() ? pill("Published", "pill-green") : pill("Draft", "pill-grey"));
            top.addClassName("apc-top");
            Span meta = new Span(p.specLine() + " \u00b7 " + p.getCategory().label());
            meta.addClassName("muted");
            Span price = new Span(s.money(p.getPrice()));
            price.addClassName("apc-price");
            Div line = new Div(price, stockPill(p));
            line.addClassName("apc-line");
            Div body = new Div(top, meta, line, actions(p));
            body.addClassName("apc-body");
            Div card = new Div(thumb(p), body);
            card.addClassName("admin-product-card");
            cards.add(card);
        }
        results.add(gridWrap, cards, listFooter(from, to, filtered.size(), "product", pageNo, pages,
                n -> { st.put("products.page", n); renderList(all, chips, results, shown); }));
    }

    private static Span stockPill(Product p) {
        return p.getStock() <= 0 ? pill("Out of stock", "pill-red")
                : pill(p.getStock() + " in stock", p.lowStock() ? "pill-amber" : "pill-green");
    }

    /** Edit, Publish/Unpublish and Delete: the same buttons in the table and on the phone cards. */
    private Component actions(Product p) {
        Button edit = outlined("Edit", VaadinIcon.EDIT, e -> dialog(p));
        Button toggle = outlined(p.isActive() ? "Unpublish" : "Publish", p.isActive() ? VaadinIcon.EYE_SLASH : VaadinIcon.EYE, e -> {
            try {
                s.products.setActive(s.requireAdmin("Products"), p.getId(), !p.isActive());
                host.refresh();
            } catch (Exception ex) { fail(ex); }
        });
        Button delete = small("Delete", VaadinIcon.TRASH, e -> confirmDelete(p), ButtonVariant.LUMO_ERROR);
        Div d = new Div(edit, toggle, delete);
        d.addClassName("row-actions");
        return d;
    }

    private void dialog(Product existing) {
        Dialog d = new Dialog();
        d.setHeaderTitle(existing == null ? "Add product" : "Edit product");
        d.setWidth("min(760px, 96vw)");

        TextField name = new TextField("Product name");
        name.setWidthFull();
        name.setPlaceholder("Jameson Irish Whiskey");
        TextField brand = new TextField("Brand (optional)");
        TextField sku = new TextField("SKU / barcode (optional)");
        List<Category> cats = s.categories.all();
        ComboBox<Category> category = new ComboBox<>("Category");
        category.setItems(cats);
        category.setItemLabelGenerator(Category::label);
        IntegerField volume = new IntegerField("Size (ml)");
        volume.setMin(1);
        volume.setPlaceholder("750");
        NumberField abv = new NumberField("Alcohol (% ABV)");
        abv.setMin(0);
        abv.setMax(96);
        abv.setStep(0.5);
        abv.setPlaceholder("40");
        NumberField price = new NumberField("Price (KES)");
        price.setMin(1);
        IntegerField low = new IntegerField("Reorder level (warn when stock reaches this)");
        low.setMin(0);
        low.setValue(5);
        low.setStepButtonsVisible(true);
        IntegerField opening = new IntegerField("Opening stock");
        opening.setMin(0);
        opening.setStepButtonsVisible(true);
        opening.setVisible(existing == null);
        TextArea description = new TextArea("Description");
        description.setWidthFull();
        description.setMaxLength(2000);
        TextField tags = new TextField("Tags (comma separated)");
        tags.setPlaceholder("Smooth, Gift idea");
        tags.setWidthFull();
        Checkbox published = new Checkbox("Published (visible to customers)", existing == null || existing.isActive());

        if (existing != null) {
            name.setValue(existing.getName());
            brand.setValue(existing.getBrand() == null ? "" : existing.getBrand());
            sku.setValue(existing.getSku() == null ? "" : existing.getSku());
            cats.stream().filter(c -> c.getId().equals(existing.getCategory().getId())).findFirst().ifPresent(category::setValue);
            if (existing.getVolumeMl() != null) volume.setValue(existing.getVolumeMl());
            if (existing.getAbv() != null) abv.setValue(existing.getAbv().doubleValue());
            price.setValue((double) existing.getPrice());
            low.setValue(existing.getLowStockThreshold());
            description.setValue(existing.getDescription() == null ? "" : existing.getDescription());
            tags.setValue(existing.getTags() == null ? "" : existing.getTags());
        }

        String[] pendingImage = new String[1];
        MultiFileMemoryBuffer buffer = new MultiFileMemoryBuffer();
        Upload upload = new Upload(buffer);
        upload.setAcceptedFileTypes("image/jpeg", "image/png", "image/webp", "image/gif");
        upload.setMaxFiles(1);
        upload.setMaxFileSize(5 * 1024 * 1024);
        upload.setDropLabel(new Span("Drop a photo here or browse (JPEG, PNG, WEBP or GIF, max 5 MB)"));
        upload.addSucceededListener(ev -> {
            try {
                pendingImage[0] = s.images.store(ev.getFileName(), ev.getMIMEType(), buffer.getInputStream(ev.getFileName()));
                Notification.show("Photo ready. It is saved with the product.");
            } catch (Exception ex) {
                Notification.show("Photo upload failed: " + ex.getMessage(), 4000, Notification.Position.MIDDLE);
            }
        });

        HorizontalLayout r1 = new HorizontalLayout(category, brand, sku);
        HorizontalLayout r2 = new HorizontalLayout(volume, abv, price);
        HorizontalLayout r3 = new HorizontalLayout(low, opening);
        VerticalLayout form = new VerticalLayout(name, r1, r2, r3, description, tags, published, new H3("Photo"), upload);
        form.setPadding(false);
        form.setWidthFull();
        d.add(form);

        Button save = primary("Save product", VaadinIcon.CHECK, e -> {
            try {
                AdminAccount me = s.requireAdmin("Products");
                if (price.isEmpty()) throw new IllegalArgumentException("Enter a price.");
                s.products.save(me, existing == null ? null : existing.getId(),
                        new ProductService.Data(name.getValue(), brand.getValue(), sku.getValue(), category.getValue(),
                                description.getValue(), tags.getValue(), volume.isEmpty() ? null : volume.getValue(),
                                abv.isEmpty() ? null : BigDecimal.valueOf(abv.getValue()), Math.round(price.getValue()),
                                low.isEmpty() ? 0 : low.getValue(), published.getValue(),
                                opening.isEmpty() ? null : opening.getValue()),
                        pendingImage[0]);
                d.close();
                host.refresh();
                Notification.show("Product saved");
            } catch (Exception ex) { fail(ex); }
        });
        d.getFooter().add(new Button("Cancel", e -> d.close()), save);
        d.open();
    }

    private void confirmDelete(Product p) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delete \"" + p.getName() + "\"?");
        d.add(new Paragraph("This removes the product for good. Past orders and the stock log keep their own record. "
                + "If you only want it off the shop for a while, use Unpublish instead."));
        Button confirm = new Button("Delete product", e -> {
            try {
                s.products.delete(s.requireAdmin("Products"), p.getId());
                d.close();
                host.refresh();
                Notification.show("Product deleted");
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Keep it", e -> d.close()), confirm);
        d.open();
    }
}
