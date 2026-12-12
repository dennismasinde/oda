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

@Route(value = "saved", layout = MainLayout.class)
@PageTitle("Saved")
public class SavedView extends Div implements BeforeEnterObserver {

    private final AuthService auth;
    private final LibraryService library;
    private final ShopConfig shop;
    private final CartService cart;
    private final Div body = new Div();
    private String sub;

    public SavedView(AuthService auth, LibraryService library, ShopConfig shop, CartService cart) {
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
        add(PageHeading.of("YOUR ACCOUNT", "Saved", "Drinks you've hearted, kept for later."), body);
        render();
    }

    private void render() {
        ProductListView.render(body, library.saved(sub), "Nothing saved yet. Tap the heart on a drink to keep it here.", shop, cart, library, sub, this::render);
    }
}
