package io.madden.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdminRoleTest {

    @Test
    void inventoryManagerCannotTouchOrdersOrCustomers() {
        AdminRole r = AdminRole.INVENTORY_MANAGER;
        assertTrue(r.canManageCatalog());
        assertFalse(r.canManageOrders());
        assertFalse(r.canManageCustomers());
        assertFalse(r.canViewReports());
    }

    @Test
    void orderManagerCannotEditCatalogOrBlockCustomers() {
        AdminRole r = AdminRole.ORDER_MANAGER;
        assertTrue(r.canManageOrders());
        assertFalse(r.canManageCatalog());
        assertFalse(r.canManageCustomers());
    }

    @Test
    void onlySuperAdminAndAdminCanBlockCustomers() {
        for (AdminRole r : AdminRole.values()) {
            assertEquals(r == AdminRole.SUPER_ADMIN || r == AdminRole.ADMIN, r.canManageCustomers(), r.name());
        }
    }
}
