package io.madden.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.auth.AdminAccount;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Administration workspace: a sidebar of sections on the left and the open section on the right.
 * Sections a role may not use are hidden, and every action re-checks the role again on the server.
 * On phones the sidebar gives way to a floating bottom bar: four main sections, and a centre "+" that
 * expands a second pill with the rest. This bar exists only on this page.
 */
@Route(value = "admin", layout = MainLayout.class)
@PageTitle("Administration")
public class AdminView extends Div implements BeforeEnterObserver, PanelHost {

    private record Section(String title, String subtitle, VaadinIcon icon) {}

    private static final Map<String, Section> SECTIONS = new LinkedHashMap<>();
    static {
        SECTIONS.put("Overview", new Section("Overview", "Sales, fulfilment and what needs attention.", VaadinIcon.DASHBOARD));
        SECTIONS.put("Orders", new Section("Orders", "Packing, dispatch, ID-checked handover and order history.", VaadinIcon.CART));
        SECTIONS.put("Customers", new Section("Customers", "Who has signed up, what they bought, and blocking.", VaadinIcon.USER_CARD));
        SECTIONS.put("Products", new Section("Products", "Bottles and packs: details, prices and photos.", VaadinIcon.CART_O));
        SECTIONS.put("Categories", new Section("Categories", "How the shop is organised.", VaadinIcon.TAGS));
        SECTIONS.put("Stock", new Section("Stock", "What is on the shelf, deliveries, counts and the log.", VaadinIcon.ARCHIVE));
        SECTIONS.put("Administrators", new Section("Staff", "Who can manage this shop.", VaadinIcon.USERS));
    }

    /** Sidebar groups; the sections above are declared in this order so each group is contiguous. */
    private static final Map<String, String> GROUP_OF = Map.of(
            "Overview", "MAIN", "Orders", "COMMERCE", "Customers", "COMMERCE", "Products", "CATALOG", "Categories", "CATALOG",
            "Stock", "STOCK", "Administrators", "MANAGEMENT");

    private final AdminServices services;
    private final Div headerActions = new Div();                 // buttons at the top right of the page header
    private final Map<String, Object> uiState = new HashMap<>();   // filters and pages, kept while a section is rebuilt
    private boolean sidebarCollapsed;
    private Div collapseToggle;
    private final Div sidebarNav = new Div();
    private final Div content = new Div();
    private final Div panel = new Div();
    private final Div header = new Div();
    private final Map<String, Div> navItems = new HashMap<>();
    private String current = "Overview";

    // Phone navigation (shown by CSS at 860px and below, in place of the sidebar)
    private static final List<String> PREFERRED_MAIN = List.of("Overview", "Orders", "Products", "Stock");
    private final Div bottomNav = new Div();
    private final Div bottomBackdrop = new Div();
    private final Div moreBar = new Div();
    private final Div fab = new Div();
    private final Map<String, Div> bottomItems = new HashMap<>();
    private Set<String> moreKeys = Set.of();
    private boolean moreOpen;

    public AdminView(AdminServices services) {
        this.services = services;
        addClassName("admin-shell");
        Div sidebar = new Div();
        sidebar.addClassName("admin-sidebar");
        collapseToggle = new Div();
        collapseToggle.addClassName("admin-collapse");
        makeButton(collapseToggle, () -> setSidebarCollapsed(!sidebarCollapsed, true));
        setSidebarCollapsed(false, false);
        sidebarNav.addClassName("admin-nav");
        sidebar.add(collapseToggle, sidebarNav);

        header.addClassNames("admin-header", "page-heading");
        headerActions.addClassName("admin-header-actions");
        panel.addClassName("admin-panel");
        content.addClassName("admin-content");
        content.add(header, panel);
        add(sidebar, content, bottomBackdrop, bottomNav);
        buildNav();
        show("Overview");
    }

    @Override
    protected void onAttach(com.vaadin.flow.component.AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        attachEvent.getUI().getPage()
                .executeJs("try { return localStorage.getItem('oda.admin.sidebar'); } catch (e) { return null; }")
                .then(String.class, v -> setSidebarCollapsed("collapsed".equals(v), false));
    }

    private void setSidebarCollapsed(boolean collapsed, boolean remember) {
        sidebarCollapsed = collapsed;
        setClassName("sidebar-collapsed", collapsed);
        collapseToggle.removeAll();
        collapseToggle.add((collapsed ? VaadinIcon.ANGLE_DOUBLE_RIGHT : VaadinIcon.ANGLE_DOUBLE_LEFT).create(), new Span("Collapse sidebar"));
        collapseToggle.getElement().setAttribute("aria-label", collapsed ? "Expand sidebar" : "Collapse sidebar");
        collapseToggle.getElement().setAttribute("title", collapsed ? "Expand sidebar" : "Collapse sidebar");
        if (remember) {
            com.vaadin.flow.component.UI.getCurrent().getPage()
                    .executeJs("try { localStorage.setItem('oda.admin.sidebar', $0); } catch (e) {}", collapsed ? "collapsed" : "open");
        }
    }

    @Override
    public void beforeEnter(BeforeEnterEvent e) {
        if (services.auth.currentUser().isEmpty()) { e.forwardTo(SignInView.class); return; }
        Optional<AdminAccount> admin = services.auth.currentAdmin();
        if (admin.isEmpty()) { e.forwardTo(HomeView.class); return; }
        if (!admin.get().getRole().usesAdminWorkspace()) { e.forwardTo(DeliveriesView.class); return; }
        e.getLocation().getQueryParameters().getSingleParameter("section").ifPresent(this::show);   // e.g. from a notification
    }

    private void buildNav() {
        sidebarNav.removeAll();
        navItems.clear();
        String[] lastGroup = {null};
        SECTIONS.forEach((key, section) -> {
            if (!services.allowed(key)) return;
            String group = GROUP_OF.getOrDefault(key, "MORE");
            if (!group.equals(lastGroup[0])) {
                Span g = new Span(group);
                g.addClassName("admin-nav-group");
                sidebarNav.add(g);
                lastGroup[0] = group;
            }
            Icon icon = section.icon().create();
            Div item = new Div(icon, new Span(section.title()));
            item.addClassName("admin-nav-item");
            item.getElement().setAttribute("title", section.title());
            item.addClickListener(e -> show(key));
            navItems.put(key, item);
            sidebarNav.add(item);
        });
        buildBottomNav();
    }

    /** Up to four main sections on the bar (preferred ones first), the rest behind the centre button. */
    private void buildBottomNav() {
        bottomNav.removeAll();
        bottomItems.clear();
        moreBar.removeAll();

        List<String> allowed = new ArrayList<>();
        SECTIONS.keySet().forEach(k -> { if (services.allowed(k)) allowed.add(k); });
        List<String> main = new ArrayList<>();
        PREFERRED_MAIN.forEach(k -> { if (allowed.contains(k)) main.add(k); });
        for (String k : allowed) { if (main.size() >= 4) break; if (!main.contains(k)) main.add(k); }
        List<String> more = new ArrayList<>(allowed);
        more.removeAll(main);
        moreKeys = Set.copyOf(more);

        Div bar = new Div();
        bar.addClassName("bottom-bar");
        int half = (main.size() + 1) / 2;
        for (int i = 0; i < main.size(); i++) {
            if (i == half && !more.isEmpty()) bar.add(fab);
            String key = main.get(i);
            Section section = SECTIONS.get(key);
            Span name = new Span(section.title());
            name.addClassName("bottom-label");
            Div item = new Div(section.icon().create(), name);
            item.addClassName("bottom-item");
            item.getElement().setAttribute("aria-label", section.title());
            item.getElement().setAttribute("title", section.title());
            makeButton(item, () -> show(key));
            bottomItems.put(key, item);
            bar.add(item);
        }
        if (!more.isEmpty() && main.size() <= half) bar.add(fab);   // very short lists: button goes last

        if (!more.isEmpty()) {
            fab.addClassName("bottom-fab");
            fab.removeAll();
            fab.add(VaadinIcon.PLUS.create());
            fab.getElement().setAttribute("aria-label", "More sections");
            fab.getElement().setAttribute("aria-expanded", "false");
            makeButton(fab, () -> setMoreOpen(!moreOpen));
            moreBar.addClassName("bottom-more");
            for (String key : more) {
                Section section = SECTIONS.get(key);
                Div item = new Div(section.icon().create(), new Span(section.title()));
                item.addClassName("more-item");
                makeButton(item, () -> show(key));
                bottomItems.put(key, item);
                moreBar.add(item);
            }
            bottomNav.add(moreBar);
        }
        bottomNav.addClassName("bottom-nav");
        bottomNav.getElement().setAttribute("role", "navigation");
        bottomNav.getElement().setAttribute("aria-label", "Administration sections");
        bottomNav.add(bar);

        bottomBackdrop.addClassName("bottom-backdrop");
        bottomBackdrop.addClickListener(e -> setMoreOpen(false));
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

    @Override
    public void show(String section) {
        if (!SECTIONS.containsKey(section) || !services.allowed(section)) section = "Overview";
        if (!section.equals(current)) {   // arriving from another section: start with clean filters (a refresh keeps them)
            String prefix = section.toLowerCase(java.util.Locale.ROOT) + ".";
            uiState.keySet().removeIf(k -> k.startsWith(prefix));
        }
        current = section;
        navItems.forEach((k, item) -> item.setClassName("active", k.equals(current)));
        bottomItems.forEach((k, item) -> item.setClassName("active", k.equals(current)));
        fab.setClassName("has-active", moreKeys.contains(current));   // the open section is behind the centre button
        setMoreOpen(false);

        Section s = SECTIONS.get(section);
        header.removeAll();
        headerActions.removeAll();
        Span eyebrow = new Span("ADMINISTRATION");
        eyebrow.addClassName("eyebrow");
        H1 title = new H1(s.title());
        title.addClassName("page-title");
        Paragraph sub = new Paragraph(s.subtitle());
        sub.addClassName("page-subtitle");
        Div heading = new Div(eyebrow, title, sub);
        heading.addClassName("admin-heading");
        header.add(heading, headerActions);

        panel.removeAll();
        try {
            panel.add(switch (section) {
                case "Orders" -> new OrdersPanel(services, this);
                case "Products" -> new ProductsPanel(services, this);
                case "Stock" -> new StockPanel(services, this);
                case "Categories" -> new CategoriesPanel(services, this);
                case "Customers" -> new CustomersPanel(services, this);
                case "Administrators" -> new AdminsPanel(services, this);
                default -> new OverviewPanel(services, this);
            });
        } catch (RuntimeException ex) {
            Notification.show("Could not load this section: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()),
                    5000, Notification.Position.MIDDLE);
        }
    }

    @Override
    public void refresh() { show(current); }

    @Override
    public void headerAction(com.vaadin.flow.component.Component action) { headerActions.add(action); }

    @Override
    public Map<String, Object> state() { return uiState; }
}