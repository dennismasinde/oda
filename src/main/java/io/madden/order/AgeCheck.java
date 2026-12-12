package io.madden.order;

import java.time.LocalDate;

/** Legal-age arithmetic, kept separate so it is easy to test. */
public final class AgeCheck {
    private AgeCheck() {}

    /** True when someone born on {@code dob} has had their {@code years}th birthday on or before {@code today}. */
    public static boolean isAtLeast(LocalDate dob, LocalDate today, int years) {
        if (dob == null || dob.isAfter(today)) return false;
        return !dob.plusYears(years).isAfter(today);
    }
}
