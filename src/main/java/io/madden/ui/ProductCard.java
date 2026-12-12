package io.madden.ui;

import io.madden.library.LibraryService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import io.madden.ShopConfig;
import io.madden.cart.CartService;
import io.madden.catalog.Product;

/** One product: photo, name, brand/size/ABV, price, stock hint and an add-to-cart button. */
class ProductCard extends Div {

    ProductCard(Product p, ShopConfig shop, CartService cart) {
        this(p, shop, cart, null, null, false, null);
    }

    /** @param sub the signed-in customer's key, or null for a guest; the heart is shown whenever {@code library} is given */
    ProductCard(Product p, ShopConfig shop, CartService cart, LibraryService library, String sub, boolean saved, Runnable onSaveChange) {
        addClassNames("product-card", "dish-card");

        Image img = new Image(p.imageSrc(), p.getName());
        img.addClassName("product-img");
        Div media = new Div(img);
        media.addClassName("product-media");
        Span chip = new Span(p.getCategory().label());
        chip.addClassName("product-chip");
        media.add(chip);
        if (library != null) media.add(new SaveToggle(library, sub, p.getId(), saved, onSaveChange));

        Span name = new Span(p.getName());
        name.addClassName("product-name");
        add(media, name);

        String spec = p.specLine();
        if (!spec.isBlank()) {
            Span s = new Span(spec);
            s.addClassName("product-spec");
            add(s);
        }
        if (!p.tagList().isEmpty()) {
            Div tags = new Div();
            tags.addClassName("dish-tags");
            for (String t : p.tagList()) {
                Span tag = new Span(t);
                tag.addClassName("dish-tag");
                tags.add(tag);
            }
            add(tags);
        }
        if (p.getDescription() != null && !p.getDescription().isBlank()) {
            Paragraph d = new Paragraph(p.getDescription());
            d.addClassName("dish-desc");
            add(d);
        }

        Span price = new Span(shop.money(p.getPrice()));
        price.addClassName("product-price");
        Div priceBox = new Div(price);
        priceBox.addClassName("price-box");
        Div foot = new Div(priceBox, stockLabel(p));
        foot.addClassName("product-foot");

        boolean soldOut = p.soldOutNow();
        Button add = new Button(soldOut ? "Out of stock" : "Add to cart", VaadinIcon.CART.create());
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add.setWidthFull();
        add.setEnabled(!soldOut);
        add.addClickListener(e -> {
            cart.add(p.getId(), 1, p.maxOrderable());
            Notification.show(p.getName() + " added to your cart", 2500, Notification.Position.BOTTOM_START);
        });
        add(foot, add);
    }

    static Span stockLabel(Product p) {
        Span s;
        if (p.soldOutNow()) { s = new Span("Out of stock"); s.addClassName("stock-out"); }
        else if (p.getStock() <= Math.min(5, Math.max(1, p.getLowStockThreshold()))) { s = new Span("Only " + p.getStock() + " left"); s.addClassName("stock-low"); }
        else { s = new Span("In stock"); s.addClassName("stock-ok"); }
        s.addClassName("stock-label");
        return s;
    }
}
