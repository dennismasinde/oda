package io.madden.order;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AgeCheckTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

    @Test
    void exactlyEighteenTodayIsAllowed() {
        assertTrue(AgeCheck.isAtLeast(LocalDate.of(2008, 12, 11), TODAY, 18));
    }

    @Test
    void oneDayShortOfEighteenIsRefused() {
        assertFalse(AgeCheck.isAtLeast(LocalDate.of(2008, 12, 12), TODAY, 18));
    }

    @Test
    void adultIsAllowed() {
        assertTrue(AgeCheck.isAtLeast(LocalDate.of(1990, 5, 1), TODAY, 18));
    }

    @Test
    void missingOrFutureDateIsRefused() {
        assertFalse(AgeCheck.isAtLeast(null, TODAY, 18));
        assertFalse(AgeCheck.isAtLeast(TODAY.plusDays(1), TODAY, 18));
    }

    @Test
    void leapDayBirthdayTurnsEighteenOnMarchFirstOrFebruary28() {
        // java.time moves Feb 29 + 18 years to Feb 28, so a 29 Feb 2008 baby counts as 18 on 28 Feb 2026.
        assertTrue(AgeCheck.isAtLeast(LocalDate.of(2008, 2, 29), LocalDate.of(2026, 2, 28), 18));
        assertFalse(AgeCheck.isAtLeast(LocalDate.of(2008, 2, 29), LocalDate.of(2026, 2, 27), 18));
    }
}
