package io.madden.order;

public final class PhoneNumbers {
    private PhoneNumbers() {}

    public static boolean isValidKenyan(String input) {
        try { normalizeKenyan(input); return true; } catch (IllegalArgumentException e) { return false; }
    }

    /** "0712 345 678", "+254712345678", "254712345678" -> "254712345678". */
    public static String normalizeKenyan(String input) {
        String phone = input == null ? "" : input.trim().replaceAll("[\\s-]", "");
        if (phone.startsWith("+254")) phone = phone.substring(1);
        if (phone.startsWith("07") || phone.startsWith("01")) phone = "254" + phone.substring(1);
        if (!phone.matches("254[17]\\d{8}")) {
            throw new IllegalArgumentException("Enter a valid Kenyan phone number, e.g. 0712 345 678.");
        }
        return phone;
    }
}
