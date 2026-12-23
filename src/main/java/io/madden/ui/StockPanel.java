package io.madden.ui;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.Component;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Locale;
import java.util.Comparator;
import java.util.Arrays;
import java.time.Instant;
import java.time.LocalDate;
import com.vaadin.flow.component.select.Select;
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

    private enum StockFilter {
        IN("In stock"), LOW("Low stock"), OUT("Out of stock");
        private final String label;
        StockFilter(String label) { this.label = label; }
        boolean matches(Product p) {
            int n = p.getStock();
            return switch (this) { case IN -> n > 0 && !p.lowStock(); case LOW -> n > 0 && p.lowStock(); case OUT -> n <= 0; };
        }
    }

    private static final String[] RANGES = {"All time", "Today", "Last 7 days", "Last 30 days"};
    private static final int[] RANGE_DAYS = {0, 1, 7, 30};

    private final AdminServices s;
    private final PanelHost host;
    private final Map<String, Object> st;

    StockPanel(AdminServices s, PanelHost host) {
        this.s = s;
        this.host = host;
        this.st = host.state();
        addClassName("admin-panel");

        List<Product> all = s.products.all();
        AtomicReference<List<Product>> shown = new AtomicReference<>(List.of());
        List<StockMovement> movements = s.inventory.recent();
        AtomicReference<List<StockMovement>> shownLog = new AtomicReference<>(List.of());

        host.headerAction(csvButton("Export stock report", "stock-report.csv", () -> {
            StringBuilder sb = new StringBuilder("Product,Brand,Category,On hand,Reorder at,Status\n");
            for (Product p : shown.get())
                sb.append(csvCell(p.getName())).append(',').append(csvCell(p.getBrand())).append(',').append(csvCell(p.getCategory().label())).append(',')
                  .append(p.getStock()).append(',').append(p.getLowStockThreshold()).append(',')
                  .append(p.getStock() <= 0 ? "Out of stock" : p.lowStock() ? "Low stock" : "In stock").append('\n');
            return sb.toString();
        }));

        Div note = callout("Online orders reserve stock when they are placed and give it back if they are cancelled or expire unpaid. "
                + "A product shows as out of stock at 0. You are warned once when a product reaches its reorder level. Every change is logged below.");

        // ---- the shelf
        TextField search = searchField("Search products, brands or category");
        search.setValue(pick(st, "stock.q", ""));
        Select<String> category = filterSelect("All categories",
                all.stream().map(p -> p.getCategory().label()).distinct().sorted().toList(), pick(st, "stock.cat", (String) null));
        Div chips = new Div();
        chips.addClassName("filter-chips");
        Div results = new Div();
        Runnable render = () -> renderShelf(all, chips, results, shown);
        search.addValueChangeListener(e -> { st.put("stock.q", e.getValue() == null ? "" : e.getValue().trim()); st.put("stock.page", 0); render.run(); });
        category.addValueChangeListener(e -> { st.put("stock.cat", isAllOption(e.getValue()) ? null : e.getValue()); st.put("stock.page", 0); render.run(); });
        Div tools = new Div(search, category);
        tools.addClassName("admin-tools");

        // ---- the log
        TextField logSearch = searchField("Search product, user, reference or note");
        logSearch.setValue(pick(st, "stock.logq", ""));
        List<String> typeLabels = Arrays.stream(MovementType.values()).map(MovementType::label).toList();
        Select<String> type = filterSelect("All movements", typeLabels, pick(st, "stock.logtype", (String) null));
        Select<String> range = new Select<>();
        range.setItems(RANGES);
        range.setValue(RANGES[Math.max(0, Arrays.stream(RANGE_DAYS).boxed().toList().indexOf(pick(st, "stock.logrange", 0)))]);
        range.addClassName("admin-filter");
        Div logResults = new Div();
        Runnable renderLog = () -> renderLog(movements, logResults, shownLog);
        logSearch.addValueChangeListener(e -> { st.put("stock.logq", e.getValue() == null ? "" : e.getValue().trim()); st.put("stock.logpage", 0); renderLog.run(); });
        type.addValueChangeListener(e -> { st.put("stock.logtype", isAllOption(e.getValue()) ? null : e.getValue()); st.put("stock.logpage", 0); renderLog.run(); });
        range.addValueChangeListener(e -> {
            int i = Arrays.asList(RANGES).indexOf(e.getValue());
            st.put("stock.logrange", i < 0 ? 0 : RANGE_DAYS[i]);
            st.put("stock.logpage", 0);
            renderLog.run();
        });
        Div logTools = new Div(logSearch, type, range);
        logTools.addClassName("admin-tools");

        add(card(note, tools, chips, results),
            card(cardHead("Stock log", csvButton("Export log", "stock-log.csv", () -> {
                StringBuilder sb = new StringBuilder("When,Product,What happened,Change,Left,Reference,Note,By\n");
                for (StockMovement m : shownLog.get())
                    sb.append(csvCell(DATE.format(m.getCreatedAt()))).append(',').append(csvCell(m.getItemName())).append(',')
                      .append(csvCell(m.getType().label())).append(',').append(m.getDelta()).append(',').append(m.getBalanceAfter()).append(',')
                      .append(csvCell(m.getReference())).append(',').append(csvCell(m.getNote())).append(',').append(csvCell(m.getActor())).append('\n');
                return sb.toString();
            })), callout("Showing the latest 300 changes."), logTools, logResults));
        render.run();
        renderLog.run();
    }

    private void renderShelf(List<Product> all, Div chips, Div results, AtomicReference<List<Product>> shown) {
        String stockName = pick(st, "stock.status", (String) null);
        StockFilter stock = stockName == null ? null : StockFilter.valueOf(stockName);
        chips.removeAll();
        for (StockFilter f : StockFilter.values()) {
            long n = all.stream().filter(f::matches).count();
            chips.add(filterChip(f.label, n, f == stock, () -> {
                st.put("stock.status", f == stock ? null : f.name());
                st.put("stock.page", 0);
                renderShelf(all, chips, results, shown);
            }));
        }
        String q = pick(st, "stock.q", "").toLowerCase(Locale.ROOT);
        String cat = pick(st, "stock.cat", (String) null);
        List<Product> filtered = all.stream()
                .filter(p -> stock == null || stock.matches(p))
                .filter(p -> cat == null || cat.equals(p.getCategory().label()))
                .filter(p -> q.isEmpty() || p.getName().toLowerCase(Locale.ROOT).contains(q)
                        || (p.getBrand() != null && p.getBrand().toLowerCase(Locale.ROOT).contains(q))
                        || p.getCategory().label().toLowerCase(Locale.ROOT).contains(q))
                .sorted(Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        shown.set(filtered);

        int pages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageNo = Math.min(pick(st, "stock.page", 0), pages - 1);
        st.put("stock.page", pageNo);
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
        g.addComponentColumn(AdminUi::productCell).setHeader("Product").setFlexGrow(1);
        g.addComponentColumn(StockPanel::onHand).setHeader("On hand").setAutoWidth(true);
        g.addColumn(Product::getLowStockThreshold).setHeader("Reorder at").setAutoWidth(true);
        g.addComponentColumn(this::receiveEditor).setHeader("Delivery");
        g.addComponentColumn(this::countEditor).setHeader("Stock count");
        g.addComponentColumn(p -> small("Write off", null, e -> writeOff(s, host, p), ButtonVariant.LUMO_ERROR)).setHeader("").setAutoWidth(true);
        g.setItems(page);
        Div gridWrap = new Div(g);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (Product p : page) {
            Span name = new Span(p.getName());
            name.addClassName("apc-name");
            Div head = new Div(name, onHand(p));
            head.addClassName("apc-top");
            Span meta = new Span(p.getCategory().label() + " \u00b7 reorder at " + p.getLowStockThreshold());
            meta.addClassName("muted");
            Div body = new Div(head, meta, labelled("Delivery", receiveEditor(p)), labelled("Stock count", countEditor(p)),
                    small("Write off", null, e -> writeOff(s, host, p), ButtonVariant.LUMO_ERROR));
            body.addClassName("apc-body");
            Div card = new Div(thumb(p), body);
            card.addClassName("admin-product-card");
            cards.add(card);
        }
        results.add(gridWrap, cards, listFooter(from, to, filtered.size(), "product", pageNo, pages,
                n -> { st.put("stock.page", n); renderShelf(all, chips, results, shown); }));
    }

    private static Span onHand(Product p) {
        return p.getStock() <= 0 ? pill("0", "pill-red") : pill(String.valueOf(p.getStock()), p.lowStock() ? "pill-amber" : "pill-green");
    }

    /** "+ qty" and Receive: adds a delivery to the stock on hand. */
    private Component receiveEditor(Product p) {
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
        add.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_PRIMARY);
        HorizontalLayout row = new HorizontalLayout(qty, add);
        row.setAlignItems(FlexComponent.Alignment.CENTER);
        return row;
    }

    /** The counted quantity and Set count: replaces the stock on hand after a count by hand. */
    private Component countEditor(Product p) {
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
        set.addThemeVariants(ButtonVariant.LUMO_SMALL);
        HorizontalLayout row = new HorizontalLayout(qty, set);
        row.setAlignItems(FlexComponent.Alignment.CENTER);
        return row;
    }

    private void renderLog(List<StockMovement> all, Div results, AtomicReference<List<StockMovement>> shown) {
        String q = pick(st, "stock.logq", "").toLowerCase(Locale.ROOT);
        String typeLabel = pick(st, "stock.logtype", (String) null);
        int days = pick(st, "stock.logrange", 0);
        Instant since = days == 0 ? Instant.EPOCH
                : LocalDate.now(io.madden.ShopConfig.ZONE).minusDays(days - 1L).atStartOfDay(io.madden.ShopConfig.ZONE).toInstant();
        List<StockMovement> filtered = all.stream()
                .filter(m -> typeLabel == null || m.getType().label().equals(typeLabel))
                .filter(m -> !m.getCreatedAt().isBefore(since))
                .filter(m -> q.isEmpty()
                        || String.valueOf(m.getItemName()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(m.getReference()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(m.getNote()).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(m.getActor()).toLowerCase(Locale.ROOT).contains(q))
                .toList();
        shown.set(filtered);

        int pages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageNo = Math.min(pick(st, "stock.logpage", 0), pages - 1);
        st.put("stock.logpage", pageNo);
        int from = pageNo * PAGE_SIZE;
        int to = Math.min(filtered.size(), from + PAGE_SIZE);

        results.removeAll();
        if (filtered.isEmpty()) {
            Paragraph none = new Paragraph("No stock changes match these filters.");
            none.addClassName("muted");
            results.add(none);
            return;
        }
        List<StockMovement> page = filtered.subList(from, to);
        Grid<StockMovement> log = styledGrid();
        log.addColumn(m -> DATE.format(m.getCreatedAt())).setHeader("When").setAutoWidth(true);
        log.addColumn(StockMovement::getItemName).setHeader("Product").setFlexGrow(1);
        log.addComponentColumn(m -> pill(m.getType().label(), "pill-grey")).setHeader("What happened").setAutoWidth(true);
        log.addComponentColumn(StockPanel::changePill).setHeader("Change").setAutoWidth(true);
        log.addColumn(StockMovement::getBalanceAfter).setHeader("Left").setAutoWidth(true);
        log.addColumn(m -> m.getReference() == null ? "" : m.getReference()).setHeader("Reference");
        log.addColumn(m -> m.getNote() == null ? "" : m.getNote()).setHeader("Note");
        log.addColumn(m -> m.getActor() == null ? "" : m.getActor()).setHeader("By");
        log.setItems(page);
        Div gridWrap = new Div(log);
        gridWrap.addClassName("admin-grid-wrap");

        Div cards = new Div();
        cards.addClassName("admin-card-list");
        for (StockMovement m : page) {
            Span name = new Span(m.getItemName());
            name.addClassName("aoc-number");
            Div top = new Div(name, changePill(m));
            top.addClassName("aoc-top");
            Div line = new Div(pill(m.getType().label(), "pill-grey"), new Span("Left " + m.getBalanceAfter()));
            line.addClassName("aoc-line");
            Span when = new Span(DATE.format(m.getCreatedAt()) + (m.getActor() == null ? "" : " \u00b7 " + m.getActor())
                    + (m.getReference() == null ? "" : " \u00b7 " + m.getReference()));
            when.addClassName("muted");
            Div card = new Div(top, line, when);
            card.addClassName("admin-order-card");
            cards.add(card);
        }
        results.add(gridWrap, cards, listFooter(from, to, filtered.size(), "change", pageNo, pages,
                n -> { st.put("stock.logpage", n); renderLog(all, results, shown); }));
    }

    private static Span changePill(StockMovement m) {
        int d = m.getDelta();
        return pill((d > 0 ? "+" : "") + d, d > 0 ? "pill-green" : d < 0 ? "pill-red" : "pill-grey");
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
