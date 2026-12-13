package io.madden.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Signs a returning customer back in when their session has ended but their remember cookie is still good. Only page
 * loads are considered (a browser asking for HTML), so images, scripts and Vaadin's own calls never trigger it.
 */
@Component
public class RememberMeFilter extends OncePerRequestFilter {

    private final RememberMeService remember;

    public RememberMeFilter(RememberMeService remember) { this.remember = remember; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (isPageLoad(req)) {
            Cookie c = cookie(req);
            if (c != null) {
                HttpSession existing = req.getSession(false);
                boolean signedIn = existing != null && existing.getAttribute(AuthService.SESSION_KEY) != null;
                if (!signedIn) {
                    boolean secure = isSecure(req);
                    Optional<RememberMeService.Restored> restored = remember.restore(c.getValue());
                    if (restored.isPresent()) {
                        if (existing != null) req.changeSessionId();   // rotate the session id on login
                        req.getSession(true).setAttribute(AuthService.SESSION_KEY, restored.get().user());
                        res.addHeader(HttpHeaders.SET_COOKIE, remember.cookie(restored.get().cookieValue(), secure).toString());
                    } else {
                        res.addHeader(HttpHeaders.SET_COOKIE, remember.clearCookie(secure).toString());
                    }
                }
            }
        }
        chain.doFilter(req, res);
    }

    static Cookie cookie(HttpServletRequest req) {
        Cookie[] all = req.getCookies();
        if (all == null) return null;
        for (Cookie c : all) if (RememberMeService.COOKIE.equals(c.getName())) return c;
        return null;
    }

    static boolean isSecure(HttpServletRequest req) {
        return req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
    }

    private static boolean isPageLoad(HttpServletRequest req) {
        if (!"GET".equals(req.getMethod()) || req.getParameter("v-r") != null) return false;
        String accept = req.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains("text/html");
    }
}
