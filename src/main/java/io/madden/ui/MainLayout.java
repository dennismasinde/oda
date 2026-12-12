package io.madden.ui;

import com.vaadin.flow.router.HighlightConditions;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouterLayout;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import io.madden.ShopConfig;
import io.madden.auth.AdminRole;
import io.madden.auth.AuthService;
import io.madden.auth.ShopUser;
import io.madden.cart.CartService;
import io.madden.notify.NotificationBroadcaster;
import io.madden.notify.NotificationItem;
import io.madden.notify.NotificationService;
import io.madden.shop.ShopStatusService;
import org.springframework.beans.factory.annotation.Value;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Header (brand, navigation, cart, account), a "closed" banner, content slot and footer. */
@SpringComponent
@UIScope
public class MainLayout extends Div implements RouterLayout, AfterNavigationObserver {

    private final Div main = new Div();
    private final Div headerLinks = new Div();   // client navigation in the header
    private final Div staffLinks = new Div();    // staff navigation in the header (administration)
    private RouterLink cartLinkRef;
    // Mobile bottom bar: tabs, a centre "+" and a tray with the rest (same component as the administration bar).
    private final Div bottomNav = new Div();
    private final Div bottomBackdrop = new Div();
    private final Div moreBar = new Div();
    private final Div fab = new Div();
    private boolean moreOpen;
    private final Div closedBanner = new Div();
    private final Span cartCount = new Span("0");
    private final CartService cart;
    private final ShopStatusService status;
    private final String googleClientId;
    private final boolean signedIn;
    private final int minAge;
    private Registration cartRegistration;
    private final NotificationService notifications;
    private final NotificationBroadcaster broadcaster;
    private final Span badge = new Span();
    private final Div panel = new Div();
    private Set<String> keys = Set.of();
    private Runnable unregister;

    public MainLayout(AuthService auth, CartService cart, ShopConfig shop, ShopStatusService status,
                      NotificationService notifications, NotificationBroadcaster broadcaster,
                      @Value("${google.client-id:}") String googleClientId) {
        this.cart = cart;
        this.status = status;
        this.notifications = notifications;
        this.broadcaster = broadcaster;
        this.googleClientId = googleClientId;
        this.minAge = shop.minAge();
        addClassName("shop-root");

        Div header = new Div();
        header.addClassName("shop-header");
        Div inner = new Div();
        inner.addClassName("shop-header-inner");

        Div brandWrap = new Div();
        brandWrap.addClassName("brand-wrap");
        RouterLink brand = new RouterLink(shop.name(), HomeView.class);
        brand.addClassName("shop-brand");
        Span brandCaption = new Span("DRINKS, DELIVERED");
        brandCaption.addClassName("brand-caption");
        brandWrap.add(brand, brandCaption);

        headerLinks.addClassName("header-links");
        headerLinks.add(headerLink("Shop", HomeView.class));

        RouterLink cartLink = new RouterLink("", CartView.class);
        cartLink.addClassName("cart-link");
        this.cartLinkRef = cartLink;
        cartLink.getElement().setAttribute("aria-label", "Your order");
        cartCount.addClassName("cart-count");
        cartLink.add(VaadinIcon.CART.create(), cartCount);

        Div actions = new Div();
        actions.addClassName("shop-actions");
        actions.add(cartLink);

        Optional<ShopUser> user = auth.currentUser();
        this.signedIn = user.isPresent();
        if (user.isPresent()) {
            ShopUser u = user.get();
            Div trigger = new Div();
            trigger.addClassName("user-trigger");
            Avatar avatar = new Avatar(u.displayName(), u.picture());
            Span name = new Span(u.displayName());
            name.addClassName("user-name");
            Icon chevron = VaadinIcon.CHEVRON_DOWN_SMALL.create();
            trigger.add(avatar, name, chevron);
            ContextMenu contextMenu = new ContextMenu(trigger);
            contextMenu.setOpenOnClick(true);
            contextMenu.addItem("My orders", e -> UI.getCurrent().navigate(OrdersView.class));
            Optional<AdminRole> role = auth.currentRole();
            if (role.map(AdminRole::usesAdminWorkspace).orElse(false)) contextMenu.addItem("Administration", e -> UI.getCurrent().navigate(AdminView.class));
            if (role.map(AdminRole::canDeliver).orElse(false)) contextMenu.addItem("My deliveries", e -> UI.getCurrent().navigate(DeliveriesView.class));
            contextMenu.addItem("Sign out", e -> auth.logout());
            actions.addComponentAtIndex(0, buildBell(u));   // bell, cart, account
            actions.add(trigger);
            headerLinks.add(headerLink("Orders", OrdersView.class), headerLink("History", HistoryView.class),
                    headerLink("Saved", SavedView.class));
            if (role.isPresent()) {
                staffLinks.add(headerLink("← Back to shop", HomeView.class, false));
                if (role.get().usesAdminWorkspace()) staffLinks.add(headerLink("Administration", AdminView.class, true));
                if (role.get().canDeliver()) staffLinks.add(headerLink("Deliveries", DeliveriesView.class, true));
            }
        } else {
            RouterLink signIn = new RouterLink("Sign in", SignInView.class);
            signIn.addClassName("sign-in-link");
            actions.add(signIn);
        }

        staffLinks.addClassNames("header-links", "header-staff-links");
        staffLinks.setVisible(false);
        inner.add(brandWrap, headerLinks, staffLinks, actions);
        header.add(inner);

        closedBanner.addClassName("closed-banner");
        closedBanner.setVisible(false);
        main.addClassName("shop-main");

        Div footer = new Div();
        footer.addClassName("shop-footer");
        footer.add(new Span("© " + java.time.Year.now() + " " + shop.name() + ". Secure payments by Pesapal (M-Pesa & cards)."));
        Span responsible = new Span("Alcohol is sold only to people aged " + shop.minAge() + " or over. ID may be checked on delivery or pickup. Please drink responsibly.");
        responsible.addClassName("age-note");
        footer.add(new Div(responsible));
        if (!shop.address().isBlank() || !shop.phone().isBlank() || !shop.hours().isBlank()) {
            Div info = new Div();
            info.addClassName("footer-info");
            if (!shop.address().isBlank()) info.add(infoItem(VaadinIcon.MAP_MARKER, shop.address()));
            if (!shop.phone().isBlank()) info.add(infoItem(VaadinIcon.PHONE, shop.phone()));
            if (!shop.hours().isBlank()) info.add(infoItem(VaadinIcon.CLOCK, shop.hours()));
            footer.add(info);
        }
        buildBottomNav(auth);
        add(header, closedBanner, main, footer, bottomBackdrop, bottomNav);
    }

    /** Shop, History, a centre "+", Saved and Orders. The "+" opens a tray with sign in or out. */
    private void buildBottomNav(AuthService auth) {
        Div bar = new Div();
        bar.addClassName("bottom-bar");
        RouterLink shopTab = navLink("Shop", VaadinIcon.HOME, HomeView.class);
        shopTab.getElement().addEventListener("click", e -> UI.getCurrent().getPage().executeJs("window.scrollTo({top:0,behavior:'smooth'})"));
        bar.add(shopTab, navLink("History", VaadinIcon.CLOCK, HistoryView.class));

        fab.addClassName("bottom-fab");
        fab.add(VaadinIcon.PLUS.create());
        fab.getElement().setAttribute("aria-label", "More");
        fab.getElement().setAttribute("aria-expanded", "false");
        makeButton(fab, () -> setMoreOpen(!moreOpen));
        bar.add(fab, navLink("Saved", VaadinIcon.HEART, SavedView.class), navLink("Orders", VaadinIcon.CLIPBOARD_TEXT, OrdersView.class));

        moreBar.addClassName("bottom-more");
        if (signedIn) moreItem("Sign out", VaadinIcon.SIGN_OUT, auth::logout);
        else moreItem("Sign in", VaadinIcon.USER, () -> UI.getCurrent().navigate(SignInView.class));

        bottomNav.addClassName("bottom-nav");
        bottomNav.getElement().setAttribute("role", "navigation");
        bottomNav.getElement().setAttribute("aria-label", "Main");
        bottomNav.add(moreBar, bar);
        bottomBackdrop.addClassName("bottom-backdrop");
        bottomBackdrop.addClickListener(e -> setMoreOpen(false));
    }

    private void moreItem(String label, VaadinIcon icon, Runnable action) {
        Div item = new Div(icon.create(), new Span(label));
        item.addClassName("more-item");
        makeButton(item, () -> { setMoreOpen(false); action.run(); });
        moreBar.add(item);
    }

    /** Click and Enter/Space both run the action; the element is announced as a button. */
    private static void makeButton(Div d, Runnable action) {
        d.getElement().setAttribute("role", "button");
        d.getElement().setAttribute("tabindex", "0");
        d.addClickListener(e -> action.run());
        d.getElement().addEventListener("keydown", e -> action.run())
                .setFilter("event.key === 'Enter' || event.key === ' '");
    }

    private void setMoreOpen(boolean open) {
        moreOpen = open;
        bottomNav.setClassName("open", open);
        bottomBackdrop.setClassName("open", open);
        fab.getElement().setAttribute("aria-expanded", String.valueOf(open));
    }

    /**
     * Client pages and staff pages (administration, deliveries) never share navigation: staff pages drop the client
     * links, the cart and the client bottom bar. Administration brings its own bottom bar on phones; deliveries has
     * none, so there the staff links stay reachable under the header.
     */
    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        String path = event.getLocation().getPath();
        boolean staff = path.startsWith("admin") || path.startsWith("deliveries");
        boolean ownBar = path.startsWith("admin");
        bottomNav.setVisible(!staff);
        bottomBackdrop.setVisible(!staff);
        headerLinks.setVisible(!staff);
        staffLinks.setVisible(staff && staffLinks.getChildren().findAny().isPresent());
        cartLinkRef.setVisible(!staff);
        setClassName("staff-area", staff);
        setClassName("staff-nobar", staff && !ownBar);   // deliveries has no bottom bar of its own, so keep its links under the header
        setMoreOpen(false);
    }

    private static RouterLink headerLink(String label, Class<? extends Component> view) {
        return headerLink(label, view, true);
    }

    private static RouterLink headerLink(String label, Class<? extends Component> view, boolean highlight) {
        RouterLink link = new RouterLink(label, view);
        link.addClassName("header-nav-link");
        if (highlight) link.setHighlightCondition(HighlightConditions.sameLocation());
        return link;
    }

    private static RouterLink navLink(String label, VaadinIcon icon, Class<? extends Component> view) {
        RouterLink link = new RouterLink();
        link.setRoute(view);
        Span text = new Span(label);
        text.addClassName("bottom-label");
        link.addClassName("bottom-item");
        link.add(icon.create(), text);
        link.setHighlightCondition(HighlightConditions.sameLocation());
        return link;
    }

    private static Span infoItem(VaadinIcon icon, String text) {
        Span s = new Span(icon.create(), new Span(text));
        s.addClassName("footer-item");
        return s;
    }

    @Override
    protected void onAttach(AttachEvent event) {
        UI ui = event.getUI();
        updateCount(cart.itemCount());
        cartRegistration = cart.addCountListener(n -> {
            try { ui.access(() -> updateCount(n)); } catch (RuntimeException ignored) { /* UI already closed */ }
        });
        AgeGate.ensure(ui, minAge);
        if (!signedIn) GoogleSignIn.install(ui, googleClientId);
        if (signedIn && !keys.isEmpty()) {
            refreshBell();
            // New notifications arrive over Push; the persisted row is what the bell lists, the push just says "look again".
            unregister = broadcaster.register(keys, item -> ui.access(() -> { refreshBell(); toast(item); }));
        }
    }

    @Override
    protected void onDetach(DetachEvent event) {
        if (cartRegistration != null) { cartRegistration.remove(); cartRegistration = null; }
        if (unregister != null) { unregister.run(); unregister = null; }
    }

    private void updateCount(int n) {
        cartCount.setText(String.valueOf(n));
        cartCount.setVisible(n > 0);
    }

    /** Re-checked on every navigation, so pausing orders shows up without a reload. */
    private void updateBanner() {
        ShopStatusService.Status s = status.current();
        closedBanner.removeAll();
        closedBanner.setVisible(!s.acceptingOrders());
        if (!s.acceptingOrders()) closedBanner.add(new Span(s.message()));
    }

    @Override
    public void showRouterLayoutContent(HasElement content) {
        updateBanner();
        panel.setVisible(false);
        main.getElement().removeAllChildren();
        if (content != null) main.getElement().appendChild(content.getElement());
    }

    // ------------------------------------------------------------------ notification bell

    private Div buildBell(ShopUser u) {
        keys = Set.of(NotificationService.customerKey(u.googleSub()), NotificationService.staffKey(u.email()));
        badge.addClassName("notif-badge");
        badge.setVisible(false);
        Div bell = new Div(VaadinIcon.BELL.create(), badge);
        bell.addClassName("notif-bell");
        bell.getElement().setAttribute("role", "button");
        bell.getElement().setAttribute("tabindex", "0");
        bell.getElement().setAttribute("aria-label", "Notifications");
        bell.addClickListener(e -> {
            boolean open = !panel.isVisible();
            panel.setVisible(open);
            if (open) renderPanel();
        });
        panel.addClassName("notif-panel");
        panel.setVisible(false);
        Div wrap = new Div(bell, panel);
        wrap.addClassName("notif-wrap");
        return wrap;
    }

    private void refreshBell() {
        if (keys.isEmpty()) return;
        long unread = notifications.unread(keys);
        badge.setText(unread > 99 ? "99+" : String.valueOf(unread));
        badge.setVisible(unread > 0);
        if (panel.isVisible()) renderPanel();
    }

    private void renderPanel() {
        panel.removeAll();
        Button markAll = new Button("Mark all read", e -> { notifications.markAllRead(keys); refreshBell(); });
        markAll.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div head = new Div(new Span("Notifications"), markAll);
        head.addClassName("notif-head");
        panel.add(head);
        List<NotificationItem> items = notifications.recent(keys);
        if (items.isEmpty()) {
            Span none = new Span("You're all caught up.");
            none.addClassName("notif-empty");
            panel.add(none);
            return;
        }
        for (NotificationItem n : items) panel.add(itemRow(n));
    }

    private Div itemRow(NotificationItem n) {
        Span title = new Span(n.title());
        title.addClassName("notif-title");
        Span message = new Span(n.message());
        message.addClassName("notif-msg");
        Span when = new Span(ago(n.createdAt()));
        when.addClassName("notif-time");
        Div row = new Div(title, message, when);
        row.addClassName("notif-item");
        if (!n.read()) row.addClassName("unread");
        row.addClickListener(e -> {
            notifications.markRead(n.id(), keys);
            panel.setVisible(false);
            refreshBell();
            if (n.link() != null) open(n.link());
        });
        return row;
    }

    private void toast(NotificationItem n) {
        Notification t = Notification.show(n.title() + ": " + n.message(), 7000, Notification.Position.TOP_END);
        t.addThemeVariants(n.negative() ? NotificationVariant.LUMO_ERROR : NotificationVariant.LUMO_SUCCESS);
    }

    /** Opens an in-app link such as "order/OD-ABC123" or "admin?section=Orders". */
    private static void open(String link) {
        int q = link.indexOf('?');
        String path = q < 0 ? link : link.substring(0, q);
        QueryParameters params = q < 0 ? QueryParameters.empty() : QueryParameters.fromString(link.substring(q + 1));
        UI.getCurrent().navigate(path, params);
    }

    private static String ago(Instant at) {
        long mins = Math.max(0, Duration.between(at, Instant.now()).toMinutes());
        if (mins < 1) return "Just now";
        if (mins < 60) return mins + " min ago";
        if (mins < 24 * 60) return (mins / 60) + " h ago";
        return Ui.DATE_TIME.format(at);
    }
}