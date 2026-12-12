package io.madden.auth;

public enum AdminRole {
    /** Everything, including who else may use the admin area. */
    SUPER_ADMIN("Super admin"),
    /** Catalogue, stock, orders and customers. */
    ADMIN("Admin"),
    /** Looks after the catalogue and stock: products, categories, restocking and counts. */
    INVENTORY_MANAGER("Inventory manager"),
    /** Runs fulfilment: packing, dispatch and handing orders over (with the ID check). */
    ORDER_MANAGER("Order manager");

    private final String label;
    AdminRole(String label) { this.label = label; }
    public String label() { return label; }

    public boolean canManageCatalog()   { return this == SUPER_ADMIN || this == ADMIN || this == INVENTORY_MANAGER; }
    public boolean canManageOrders()    { return this == SUPER_ADMIN || this == ADMIN || this == ORDER_MANAGER; }
    /** Seeing and blocking customers. Deliberately narrower than orders: it affects who may buy alcohol. */
    public boolean canManageCustomers() { return this == SUPER_ADMIN || this == ADMIN; }
    public boolean canViewReports()     { return this == SUPER_ADMIN || this == ADMIN; }
}
