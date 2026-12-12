package io.madden.catalog;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ProductTest {

    private static Product product(Integer ml, String abv, String brand) {
        Category c = new Category("WHISKY", "Whisky", 1);
        Product p = new Product("Test", c, 1000);
        p.update("Test", brand, null, c, null, "Smooth, Gift idea", ml, abv == null ? null : new BigDecimal(abv), 1000, 5, true);
        return p;
    }

    @Test
    void sizeLabels() {
        assertEquals("750 ml", product(750, null, null).sizeLabel());
        assertEquals("1 L", product(1000, null, null).sizeLabel());
        assertEquals("1.5 L", product(1500, null, null).sizeLabel());
        assertEquals("1.25 L", product(1250, null, null).sizeLabel());
        assertEquals("", product(null, null, null).sizeLabel());
    }

    @Test
    void abvAndSpecLine() {
        Product p = product(750, "40.0", "Sample");
        assertEquals("40% ABV", p.abvLabel());
        assertEquals("Sample · 750 ml · 40% ABV", p.specLine());
        assertEquals("", product(null, null, null).specLine());
    }

    @Test
    void stockRules() {
        Product p = product(750, null, null);
        assertTrue(p.soldOutNow());
        assertEquals(0, p.maxOrderable());
        p.setStock(6);
        assertFalse(p.soldOutNow());
        assertFalse(p.lowStock());
        p.setStock(5);
        assertTrue(p.lowStock());
        p.setStock(-2);                         // a late payment can push the count below zero
        assertEquals(0, p.maxOrderable());
    }

    @Test
    void tagsAreSplitAndTrimmed() {
        assertEquals(java.util.List.of("Smooth", "Gift idea"), product(750, null, null).tagList());
    }
}
