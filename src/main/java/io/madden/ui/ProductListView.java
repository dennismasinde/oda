package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import io.madden.ShopConfig;
import io.madden.cart.CartService;
import io.madden.catalog.Product;
import io.madden.library.LibraryService;
import java.util.List;
import java.util.Set;

/** Grid of product cards for a signed-in customer's own lists (saved drinks, order again). */
final class ProductListView {
    private ProductListView() {}

    static void render(Div body, List<Product> list, String emptyText, ShopConfig shop, CartService cart,
                       LibraryService library, String sub, Runnable onSaveChange) {
        body.removeAll();
        if (list.isEmpty()) {
            Button browse = new Button("Browse drinks", e -> UI.getCurrent().navigate(HomeView.class));
            browse.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            Div empty = new Div(new Paragraph(emptyText), browse);
            empty.addClassName("empty-state");
            body.add(empty);
            return;
        }
        Set<Long> saved = library.savedIds(sub);
        Div grid = new Div();
        grid.addClassName("product-grid");
        for (Product p : list) grid.add(new ProductCard(p, shop, cart, library, sub, saved.contains(p.getId()), onSaveChange));
        body.add(grid);
    }
}
