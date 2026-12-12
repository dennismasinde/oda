package io.madden.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.auth.AuthService;
import io.madden.auth.ShopUser;
import io.madden.cart.CartService;
import io.madden.library.LibraryService;

@Route(value = "history", layout = MainLayout.class)
@PageTitle("History")
public class HistoryView extends Div implements BeforeEnterObserver {

    private final AuthService auth;
    private final LibraryService library;
    private final ShopConfig shop;
    private final CartService cart;
    private final Div body = new Div();
    private String sub;

    public HistoryView(AuthService auth, LibraryService library, ShopConfig shop, CartService cart) {
        this.auth = auth;
        this.library = library;
        this.shop = shop;
        this.cart = cart;
        addClassName("page");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        var user = auth.currentUser();
        if (user.isEmpty()) { event.rerouteTo(SignInView.class); return; }
        sub = user.map(ShopUser::googleSub).get();
        removeAll();
        add(PageHeading.of("YOUR ACCOUNT", "History", "Drinks you've ordered before, ready to order again."), body);
        render();
    }

    private void render() {
        ProductListView.render(body, library.orderedBefore(sub), "No past orders yet. Once you have paid for an order, its drinks will show up here.", shop, cart, library, sub, null);
    }
}
