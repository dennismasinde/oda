package io.madden.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Keep me signed in": after a successful Google sign-in the browser gets a long-lived cookie. When the session has
 * ended (idle timeout, restart, redeploy) the cookie signs the customer back in without another Google round trip.
 * Each use replaces the validator, so a stolen cookie works at most once before the real owner's next visit exposes
 * it, and a wrong validator for a known selector revokes everything that customer has.
 */
@Service
public class RememberMeService {

    public static final String COOKIE = "remember_login";
    private static final Logger log = LoggerFactory.getLogger(RememberMeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RememberTokenRepository tokens;
    private final CustomerRepository customers;
    private final Duration lifetime;

    public RememberMeService(RememberTokenRepository tokens, CustomerRepository customers,
                             @Value("${auth.remember.days:90}") long days) {
        this.tokens = tokens;
        this.customers = customers;
        this.lifetime = Duration.ofDays(Math.max(1, days));
    }

    /** What a successful restore gives back: the user to sign in, and the replacement cookie value. */
    public record Restored(ShopUser user, String cookieValue) {}

    /** Starts a remembered login for this customer and returns the cookie value to hand to the browser. */
    @Transactional
    public String issue(String customerSub) {
        String selector = random(18);
        String validator = random(32);
        tokens.save(new RememberToken(selector, hash(validator), customerSub, Instant.now().plus(lifetime)));
        return selector + "." + validator;
    }

    /** Checks a cookie. Empty when it is malformed, unknown, expired, wrong, or the customer is blocked or gone. */
    @Transactional
    public Optional<Restored> restore(String cookieValue) {
        if (cookieValue == null) return Optional.empty();
        int dot = cookieValue.indexOf('.');
        if (dot <= 0 || dot == cookieValue.length() - 1) return Optional.empty();
        String selector = cookieValue.substring(0, dot);
        String validator = cookieValue.substring(dot + 1);

        RememberToken t = tokens.findBySelector(selector).orElse(null);
        if (t == null) return Optional.empty();
        if (t.getExpiresAt().isBefore(Instant.now())) {
            tokens.deleteBySelector(selector);
            return Optional.empty();
        }
        if (!MessageDigest.isEqual(hash(validator).getBytes(StandardCharsets.UTF_8), t.getValidatorHash().getBytes(StandardCharsets.UTF_8))) {
            // A real selector with the wrong validator: this cookie was copied or replayed. End all of this customer's logins.
            log.warn("REMEMBER-ME: bad validator for a known login, revoking all remembered logins of that customer");
            tokens.deleteByCustomerSub(t.getCustomerSub());
            return Optional.empty();
        }
        Customer c = customers.findByGoogleSub(t.getCustomerSub()).orElse(null);
        if (c == null || c.isBlocked()) {
            tokens.deleteByCustomerSub(t.getCustomerSub());
            return Optional.empty();
        }
        String newValidator = random(32);
        t.rotate(hash(newValidator), Instant.now().plus(lifetime));
        ShopUser user = new ShopUser(c.getGoogleSub(), c.getEmail(), c.getFullName(), c.getPictureUrl());
        return Optional.of(new Restored(user, selector + "." + newValidator));
    }

    /** Forgets this one browser (sign out). */
    @Transactional
    public void revoke(String cookieValue) {
        if (cookieValue == null) return;
        int dot = cookieValue.indexOf('.');
        if (dot > 0) tokens.deleteBySelector(cookieValue.substring(0, dot));
    }

    /** Forgets every browser of this customer (for example when they are blocked). */
    @Transactional
    public void revokeAll(String customerSub) { tokens.deleteByCustomerSub(customerSub); }

    @Scheduled(cron = "0 45 3 * * *", zone = "Africa/Nairobi")
    @Transactional
    public void purgeExpired() { tokens.deleteByExpiresAtBefore(Instant.now()); }

    public ResponseCookie cookie(String value, boolean secure) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secure).sameSite("Lax").path("/").maxAge(lifetime).build();
    }

    public ResponseCookie clearCookie(boolean secure) {
        return ResponseCookie.from(COOKIE, "").httpOnly(true).secure(secure).sameSite("Lax").path("/").maxAge(Duration.ZERO).build();
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String hash(String validator) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(validator.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);   // SHA-256 is always available
        }
    }
}
