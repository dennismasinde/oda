package io.madden.payment;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a customer's full name into the first / middle / last names Pesapal insists on. Pesapal rejects empty
 * names and any character other than letters, digits, dash, underscore, dot and colon (so spaces, apostrophes
 * and accents all fail), so names are cleaned and any missing part becomes "-".
 */
public final class PesapalNames {

    public record Parts(String first, String middle, String last) {}

    private static final String PLACEHOLDER = "-";
    private static final int MAX_LENGTH = 50;

    private PesapalNames() {}

    public static Parts split(String fullName) {
        List<String> tokens = new ArrayList<>();
        if (fullName != null) {
            for (String raw : fullName.trim().split("\\s+")) {
                String clean = clean(raw);
                if (!clean.isEmpty()) tokens.add(clean);
            }
        }
        if (tokens.isEmpty()) return new Parts("Customer", PLACEHOLDER, PLACEHOLDER);
        if (tokens.size() == 1) return new Parts(tokens.get(0), PLACEHOLDER, PLACEHOLDER);
        String first = tokens.get(0);
        String last = tokens.get(tokens.size() - 1);
        String middle = tokens.size() == 2 ? PLACEHOLDER : cap(String.join("-", tokens.subList(1, tokens.size() - 1)));
        return new Parts(first, middle, last);
    }

    /** Strips accents, then drops anything Pesapal doesn't accept. */
    private static String clean(String s) {
        String ascii = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return cap(ascii.replaceAll("[^A-Za-z0-9._:-]", ""));
    }

    private static String cap(String s) {
        return s.length() > MAX_LENGTH ? s.substring(0, MAX_LENGTH) : s;
    }
}
