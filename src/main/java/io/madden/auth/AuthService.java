package io.madden.auth;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Reads the signed-in user that {@link GoogleAuthController} put in the HTTP session. */
@Service
public class AuthService {

    private final AdminAccessService adminAccess;

    public AuthService(AdminAccessService adminAccess) { this.adminAccess = adminAccess; }

    public boolean isAdmin() { return currentUser().flatMap(u -> adminAccess.findEnabled(u.email())).isPresent(); }
    public Optional<AdminRole> currentRole() { return currentAdmin().map(AdminAccount::getRole); }
    public Optional<AdminAccount> currentAdmin() { return currentUser().flatMap(u -> adminAccess.findEnabled(u.email())); }

    public static final String SESSION_KEY = "shopUser";

    public Optional<ShopUser> currentUser() {
        VaadinSession vs = VaadinSession.getCurrent();
        if (vs == null || vs.getSession() == null) return Optional.empty();
        Object o = vs.getSession().getAttribute(SESSION_KEY);
        return o instanceof ShopUser u ? Optional.of(u) : Optional.empty();
    }

    /** Signs out of this browser: forgets the remembered login, ends the session (and with it the cart) and returns to the front page. */
    public void logout() {
        UI.getCurrent().getPage().executeJs(
                "fetch('/api/auth/logout',{method:'POST',credentials:'same-origin'}).finally(function(){window.location.href='/';});");
    }
}
