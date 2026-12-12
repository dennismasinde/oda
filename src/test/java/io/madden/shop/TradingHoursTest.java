package io.madden.shop;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class TradingHoursTest {

    @Test
    void daytimeWindow() {
        TradingHours h = new TradingHours("09:00", "22:00", true);
        assertFalse(h.isOpen(LocalTime.of(8, 59)));
        assertTrue(h.isOpen(LocalTime.of(9, 0)));
        assertTrue(h.isOpen(LocalTime.of(21, 59)));
        assertFalse(h.isOpen(LocalTime.of(22, 0)));
        assertEquals("09:00 to 22:00", h.describe());
    }

    @Test
    void overnightWindowWrapsPastMidnight() {
        TradingHours h = new TradingHours("18:00", "02:00", true);
        assertTrue(h.isOpen(LocalTime.of(23, 30)));
        assertTrue(h.isOpen(LocalTime.of(1, 59)));
        assertFalse(h.isOpen(LocalTime.of(2, 0)));
        assertFalse(h.isOpen(LocalTime.of(12, 0)));
        assertTrue(h.isOpen(LocalTime.of(18, 0)));
    }

    @Test
    void equalTimesMeanAllDay() {
        TradingHours h = new TradingHours("00:00", "00:00", true);
        assertTrue(h.isOpen(LocalTime.of(3, 0)));
        assertEquals("all day", h.describe());
    }

    @Test
    void enforcementCanBeSwitchedOff() {
        TradingHours h = new TradingHours("09:00", "22:00", false);
        assertTrue(h.isOpen(LocalTime.of(4, 0)));
    }
}
