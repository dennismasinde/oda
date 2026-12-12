package io.madden.ui;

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
}
