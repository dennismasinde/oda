package io.madden.ui;

import io.madden.ShopConfig;
import io.madden.auth.AdminAccessService;
import io.madden.auth.AdminAccount;
import io.madden.auth.AdminAccountRepository;
import io.madden.auth.AdminRole;
import io.madden.auth.AuthService;
import io.madden.auth.CustomerService;
import io.madden.catalog.CategoryService;
import io.madden.catalog.ImageStorage;
import io.madden.catalog.ProductService;
import io.madden.inventory.InventoryService;
import io.madden.order.OrderRepository;
import io.madden.order.OrderService;
import io.madden.report.ReportService;
import io.madden.shop.ShopStatusService;
import org.springframework.stereotype.Component;

/** Everything the admin panels need, in one injectable bundle, plus the access rules for each section. */
@Component
public class AdminServices {

    final AuthService auth;
    final AdminAccountRepository admins;
    final AdminAccessService access;
    final ProductService products;
    final CategoryService categories;
    final ImageStorage images;
    final InventoryService inventory;
    final OrderRepository orders;
    final OrderService orderService;
    final CustomerService customers;
    final ReportService reports;
    final ShopStatusService shopStatus;
    final ShopConfig shop;

    public AdminServices(AuthService auth, AdminAccountRepository admins, AdminAccessService access,
                         ProductService products, CategoryService categories, ImageStorage images,
                         InventoryService inventory, OrderRepository orders, OrderService orderService,
                         CustomerService customers, ReportService reports, ShopStatusService shopStatus,
                         ShopConfig shop) {
        this.auth = auth;
        this.admins = admins;
        this.access = access;
        this.products = products;
        this.categories = categories;
        this.images = images;
        this.inventory = inventory;
        this.orders = orders;
        this.orderService = orderService;
        this.customers = customers;
        this.reports = reports;
        this.shopStatus = shopStatus;
        this.shop = shop;
    }

    String money(long amount) { return shop.money(amount); }

    AdminRole role() { return auth.currentAdmin().map(AdminAccount::getRole).orElse(AdminRole.ORDER_MANAGER); }

    boolean allowed(String section) { return allowedFor(role(), section); }

    static boolean allowedFor(AdminRole role, String section) {
        return switch (section) {
            case "Administrators" -> role == AdminRole.SUPER_ADMIN;
            case "Products", "Categories", "Stock" -> role.canManageCatalog();
            case "Orders" -> role.canManageOrders();
            case "Customers" -> role.canManageCustomers();
            default -> true;    // Overview: every role, with money figures limited to those who may view reports
        };
    }

    /** Re-checks, at the moment of an action, that the signed-in person is still an enabled admin allowed to do it. */
    AdminAccount requireAdmin(String section) {
        AdminAccount a = auth.currentAdmin().orElseThrow(() -> new SecurityException("Your administrator access has ended."));
        if (!allowedFor(a.getRole(), section)) throw new SecurityException("You do not have access to this action.");
        return a;
    }
}
