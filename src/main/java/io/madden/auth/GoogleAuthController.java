package io.madden.auth;

import org.springframework.http.HttpHeaders;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.jackson2.JacksonFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.Map;

/**
 * Receives the Google One Tap / button credential (an ID token), verifies it against
 * our client id, and stores the customer in the HTTP session.
 */
@RestController
@RequestMapping("/api/auth")
public class GoogleAuthController {

    private final String clientId;
    private final GoogleIdTokenVerifier verifier;
    private final CustomerRepository customers;
    private final AdminAccessService adminAccess;
    private final RememberMeService remember;

    public GoogleAuthController(@Value("${google.client-id:}") String clientId, CustomerRepository customers, AdminAccessService adminAccess,
                                RememberMeService remember) throws Exception {
        this.clientId = clientId;
        this.customers = customers;
        this.adminAccess = adminAccess;
        this.remember = remember;
        this.verifier = new GoogleIdTokenVerifier.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                JacksonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList(clientId))
                .build();
    }

    @PostMapping("/google")
    public ResponseEntity<?> google(@RequestBody Map<String, String> body, HttpServletRequest request, HttpServletResponse response) throws Exception {
        if (clientId.isBlank()) return ResponseEntity.status(503).body(Map.of("message", "Google Sign-In is not configured yet."));
        String credential = body.getOrDefault("credential", "");
        if (credential.isBlank()) return ResponseEntity.badRequest().body(Map.of("message", "Missing Google credential."));

        GoogleIdToken token = verifier.verify(credential);
        if (token == null) return ResponseEntity.status(401).body(Map.of("message", "Invalid Google credential."));

        GoogleIdToken.Payload p = token.getPayload();
        String email = p.getEmail();
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(p.getEmailVerified())) {
            return ResponseEntity.status(403).body(Map.of("message", "Your Google email address is not verified."));
        }
        String sub = p.getSubject();
        String name = (String) p.get("name");
        String picture = (String) p.get("picture");

        Customer existing = customers.findByGoogleSub(sub).orElse(null);
        if (existing != null && existing.isBlocked()) {
            return ResponseEntity.status(403).body(Map.of("message", "This account has been suspended. Please contact us."));
        }
        Customer customer = existing != null ? existing : new Customer(sub, email, name, picture);
        customer.touchLogin(email, name, picture);
        customers.save(customer);
        adminAccess.recordLogin(email);

        // Rotate the session id on login (session-fixation protection).
        if (request.getSession(false) != null) request.changeSessionId();
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthService.SESSION_KEY, new ShopUser(sub, email, name, picture));
        // Keep them signed in on this browser after the session ends (idle timeout, restart, redeploy).
        response.addHeader(HttpHeaders.SET_COOKIE,
                remember.cookie(remember.issue(sub), RememberMeFilter.isSecure(request)).toString());
        return ResponseEntity.ok(Map.of("authenticated", true));
    }

    /** Sign out: forget this browser's remembered login, end the session and clear the cookie. */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {
        Cookie c = RememberMeFilter.cookie(request);
        if (c != null) remember.revoke(c.getValue());
        response.addHeader(HttpHeaders.SET_COOKIE, remember.clearCookie(RememberMeFilter.isSecure(request)).toString());
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return ResponseEntity.ok(Map.of("authenticated", false));
    }
}
