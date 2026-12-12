package io.madden.ui;

import java.util.Set;
import io.madden.library.LibraryService;
import io.madden.auth.ShopUser;
import io.madden.auth.AuthService;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.ShopConfig;
import io.madden.cart.CartService;
import io.madden.catalog.CatalogService;
import io.madden.catalog.CatalogService.SortOption;
import io.madden.catalog.Category;
import io.madden.catalog.CategoryService;
import io.madden.catalog.Product;

import java.util.List;
import java.util.Locale;

/** The shop front: a short hero, then browse by category, search and sort. */
@Route(value = "", layout = MainLayout.class)
@PageTitle("Shop")
public class HomeView extends Div {

    private final AuthService auth;
    private final LibraryService library;
    private final CatalogService catalog;
    private final CartService cart;
    private final ShopConfig shop;
    private final List<Category> categories;

    private final Tabs tabs = new Tabs();
    private final TextField search = new TextField();
    private final Select<SortOption> sort = new Select<>();
    private final Div grid = new Div();

    public HomeView(CatalogService catalog, CartService cart, ShopConfig shop, CategoryService categoryService,
                    AuthService auth, LibraryService library) {
        this.auth = auth;
        this.library = library;
        this.catalog = catalog;
        this.cart = cart;
        this.shop = shop;
        this.categories = categoryService.all();
        addClassName("page");

        Div hero = new Div();
        hero.addClassName("shop-hero");
        Div copy = new Div();
        copy.addClassName("shop-hero-copy");
        Span eyebrow = new Span((shop.minAge() + "+ ONLY").toUpperCase(Locale.ENGLISH));
        eyebrow.addClassName("eyebrow");
        Span accent = new Span("Your drinks, delivered.");
        accent.addClassName("hero-accent");
        H1 title = new H1();
        title.addClassName("hero-title");
        title.add(new Text(shop.name() + ". "), accent);
        Paragraph sub = new Paragraph(shop.tagline() + " Order for delivery or pickup and pay with M-Pesa or card.");
        sub.addClassName("hero-subtitle");
        copy.add(eyebrow, title, sub);
        hero.add(copy);

        tabs.add(new Tab("All"));
        for (Category c : categories) tabs.add(new Tab(c.label()));
        tabs.addSelectedChangeListener(e -> refresh());
        tabs.addClassName("category-tabs");

        search.setPlaceholder("Search drinks or brands…");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.setValueChangeTimeout(300);
        search.addValueChangeListener(e -> refresh());
        search.addClassName("search-field");

        sort.setItems(SortOption.values());
        sort.setItemLabelGenerator(SortOption::label);
        sort.setValue(SortOption.NAME);
        sort.addValueChangeListener(e -> refresh());
        sort.setAriaLabel("Sort products");

        Div toolbar = new Div(search, sort);
        toolbar.addClassName("toolbar");
        grid.addClassName("product-grid");
        Div bar = new Div(tabs, toolbar);
        bar.addClassName("catalogue-bar");
        add(hero, bar, grid);
        refresh();
    }

    private Category selectedCategory() {
        int i = tabs.getSelectedIndex();
        return i <= 0 || i > categories.size() ? null : categories.get(i - 1);
    }

    private void refresh() {
        grid.removeAll();
        List<Product> found = catalog.browse(search.getValue(), selectedCategory(), sort.getValue());
        if (found.isEmpty()) {
            Div empty = new Div(new Paragraph("Nothing matches your search. Try another word or category."));
            empty.addClassName("empty-state");
            grid.add(empty);
            return;
        }
        String customerSub = auth.currentUser().map(ShopUser::googleSub).orElse(null);
        Set<Long> saved = customerSub == null ? Set.of() : library.savedIds(customerSub);
        for (Product p : found) grid.add(new ProductCard(p, shop, cart, library, customerSub, saved.contains(p.getId()), null));
    }
}
