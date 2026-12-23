package io.madden.ui;

import java.util.function.Supplier;
import java.util.function.Consumer;
import java.util.TreeSet;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.madden.catalog.Product;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Small building blocks shared by the admin panels. */
final class AdminUi {
    private AdminUi() {}

    static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.of("Africa/Nairobi"));

    static void fail(Exception ex) {
        Notification.show(ex.getMessage() == null ? "Something went wrong." : ex.getMessage(), 4000, Notification.Position.MIDDLE);
    }

    static Div card(Component... children) {
        Div d = new Div(children);
        d.addClassName("admin-card");
        return d;
    }

    static Div cardHead(String title, Component action) {
        Div d = new Div(new H2(title));
        d.addClassName("admin-card-head");
        if (action != null) d.add(action);
        return d;
    }

    static Span pill(String text, String kind) {
        Span s = new Span(text);
        s.addClassNames("pill", kind);
        return s;
    }

    static Div metric(String label, String value, String hint, VaadinIcon icon) {
        Div bubble = new Div(icon.create());
        bubble.addClassName("metric-icon");
        Span l = new Span(label);
        l.addClassName("metric-label");
        Div top = new Div(bubble, l);
        top.addClassName("metric-top");
        Span v = new Span(value);
        v.addClassName("metric-value");
        Span h = new Span(hint);
        h.addClassName("metric-hint");
        Div d = new Div(top, v, h);
        d.addClassName("admin-metric");
        return d;
    }

    static Image thumb(Product m) {
        Image img = new Image(m.imageSrc(), m.getName());
        img.addClassName("admin-thumb");
        return img;
    }

    /** Thumbnail + name and size, for grids. */
    static Component productCell(Product m) {
        Span name = new Span(m.getName() + (m.sizeLabel().isBlank() ? "" : " · " + m.sizeLabel()));
        name.addClassName("low-name");
        Div d = new Div(thumb(m), name);
        d.addClassName("low-row");
        d.getStyle().set("border-bottom", "0").set("padding", "0");
        return d;
    }

    static <T> Grid<T> styledGrid() {
        Grid<T> g = new Grid<>();
        g.setAllRowsVisible(true);
        g.setWidthFull();
        return g;
    }

    static TextField searchField(String placeholder) {
        TextField t = new TextField();
        t.setPlaceholder(placeholder);
        t.setPrefixComponent(VaadinIcon.SEARCH.create());
        t.setClearButtonVisible(true);
        t.setValueChangeMode(ValueChangeMode.LAZY);
        t.setValueChangeTimeout(250);
        t.addClassName("admin-search");
        return t;
    }

    static Button primary(String label, VaadinIcon icon, ComponentEventListener<ClickEvent<Button>> l) {
        Button b = new Button(label, icon.create(), l);
        b.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        return b;
    }

    /** A small tertiary button for grid rows. */
    static Button small(String label, VaadinIcon icon, ComponentEventListener<ClickEvent<Button>> l, ButtonVariant... extra) {
        Button b = icon == null ? new Button(label, l) : new Button(label, icon.create(), l);
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        if (extra.length > 0) b.addThemeVariants(extra);
        return b;
    }

    static HorizontalLayout row(Component... c) {
        HorizontalLayout h = new HorizontalLayout(c);
        h.setSpacing(false);
        return h;
    }

    /** 12,500 -> "12.5k" for chart labels. */
    static String compact(long v) {
        return v >= 1000 ? String.format(java.util.Locale.ENGLISH, "%.1fk", v / 1000.0) : String.valueOf(v);
    }

    // ------------------------------------------------------------------ the shared list pattern

    static final int PAGE_SIZE = 10;

    @SuppressWarnings("unchecked")
    static <T> T pick(Map<String, Object> state, String key, T fallback) {
        Object v = state.get(key);
        return v == null ? fallback : (T) v;
    }

    /** A shaded information strip with an icon, for the notes at the top of a screen. */
    static Div callout(String text) {
        Div d = new Div(VaadinIcon.INFO_CIRCLE_O.create(), new Span(text));
        d.addClassName("admin-callout");
        return d;
    }

    /** A button that downloads whatever the supplier returns, as a CSV that opens cleanly in Excel. */
    static Component csvButton(String label, String fileName, Supplier<String> csv) {
        StreamResource res = new StreamResource(fileName, () -> new ByteArrayInputStream(("\uFEFF" + csv.get()).getBytes(StandardCharsets.UTF_8)));
        Button b = new Button(label, VaadinIcon.DOWNLOAD_ALT.create());
        Anchor a = new Anchor(res, "");
        a.getElement().setAttribute("download", true);
        a.add(b);
        a.addClassName("admin-export");
        return a;
    }

    static String csvCell(String v) {
        if (v == null) return "";
        String x = v.replace("\"", "\"\"");
        return x.contains(",") || x.contains("\"") || x.contains("\n") ? "\"" + x + "\"" : x;
    }

    /** A status chip with a count; clicking it runs the action. */
    static Div filterChip(String label, long count, boolean active, Runnable onClick) {
        Span n = new Span(String.valueOf(count));
        n.addClassName("count");
        Div chip = new Div(new Span(label), n);
        chip.addClassName("filter-chip");
        chip.setClassName("active", active);
        chip.getElement().setAttribute("role", "button");
        chip.getElement().setAttribute("tabindex", "0");
        chip.getElement().setAttribute("aria-pressed", String.valueOf(active));
        chip.addClickListener(e -> onClick.run());
        chip.getElement().addEventListener("keydown", e -> onClick.run()).setFilter("event.key === 'Enter' || event.key === ' '");
        return chip;
    }

    static Select<String> filterSelect(String allLabel, List<String> options, String current) {
        Select<String> s = new Select<>();
        List<String> items = new ArrayList<>();
        items.add(allLabel);
        items.addAll(options);
        s.setItems(items);
        s.setValue(current != null && options.contains(current) ? current : allLabel);
        s.addClassName("admin-filter");
        return s;
    }

    static boolean isAllOption(String value) { return value == null || value.startsWith("All "); }

    /** Previous, 1 2 3 \u2026 N, Next. Shows the first, last and current pages with their neighbours. */
    static Div pager(int page, int pages, Consumer<Integer> go) {
        Div d = new Div();
        d.addClassName("admin-pager");
        Button prev = new Button("Previous", e -> go.accept(page - 1));
        prev.setEnabled(page > 0);
        prev.addThemeVariants(ButtonVariant.LUMO_SMALL);
        d.add(prev);
        TreeSet<Integer> show = new TreeSet<>();
        for (int i : new int[] {0, page - 1, page, page + 1, pages - 1}) if (i >= 0 && i < pages) show.add(i);
        int last = -1;
        for (int i : show) {
            if (last >= 0 && i > last + 1) { Span gap = new Span("\u2026"); gap.addClassName("pager-gap"); d.add(gap); }
            Button b = new Button(String.valueOf(i + 1), e -> go.accept(i));
            b.addThemeVariants(ButtonVariant.LUMO_SMALL);
            if (i == page) { b.addClassName("current"); b.getElement().setAttribute("aria-current", "page"); }
            d.add(b);
            last = i;
        }
        Button next = new Button("Next", e -> go.accept(page + 1));
        next.setEnabled(page < pages - 1);
        next.addThemeVariants(ButtonVariant.LUMO_SMALL);
        d.add(next);
        return d;
    }

    /** "Showing 1-10 of 42 things", and the pager when there is more than one page. */
    static Div listFooter(int from, int to, int total, String noun, int page, int pages, Consumer<Integer> go) {
        Span count = new Span("Showing " + (from + 1) + "\u2013" + to + " of " + total + " " + noun + (total == 1 ? "" : "s"));
        count.addClassName("muted");
        Div footer = new Div(count);
        footer.addClassName("admin-list-footer");
        if (pages > 1) footer.add(pager(page, pages, go));
        return footer;
    }

    static Component labelled(String label, Component c) {
        Span l = new Span(label);
        l.addClassName("muted");
        Div d = new Div(l, c);
        d.addClassName("apc-edit");
        return d;
    }

    /** A small outlined button for list rows and phone cards. */
    static Button outlined(String label, VaadinIcon icon, ComponentEventListener<ClickEvent<Button>> l) {
        Button b = icon == null ? new Button(label, l) : new Button(label, icon.create(), l);
        b.addThemeVariants(ButtonVariant.LUMO_SMALL);
        return b;
    }
}
