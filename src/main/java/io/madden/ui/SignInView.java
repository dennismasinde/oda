package io.madden.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import io.madden.auth.AuthService;
import org.springframework.beans.factory.annotation.Value;

/**
 * Sign-in page. Protected views (checkout, orders) show this in place via rerouteTo,
 * keeping their URL, so after Google sign-in the page reload lands the customer back where they were.
 */
@Route(value = "login", layout = MainLayout.class)
@PageTitle("Sign in")
public class SignInView extends Div implements BeforeEnterObserver {

    private final AuthService auth;

    public SignInView(AuthService auth, io.madden.ShopConfig shop, @Value("${google.client-id:}") String clientId) {
        this.auth = auth;
        addClassName("narrow-card");
        Div brand = new Div(new Span(shop.name().substring(0, 1).toUpperCase()));
        brand.addClassName("signin-mark");
        Span eyebrow = new Span("WELCOME");
        eyebrow.addClassName("eyebrow");
        H2 title = new H2("Good to see you.");
        title.addClassName("signin-title");
        Paragraph intro = new Paragraph("Sign in with Google to order faster and follow your order from our shelves to your door.");
        intro.addClassName("signin-copy");
        add(brand, eyebrow, title, intro);
        if (clientId == null || clientId.isBlank()) {
            Paragraph warn = new Paragraph("Google Sign-In is not configured. Set GOOGLE_CLIENT_ID and restart.");
            warn.addClassName("notice-warning");
            add(warn);
        } else {
            Div button = new Div();
            button.setId("google-signin-button");
            button.addClassName("google-signin-button");
            add(button);
        }
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (auth.currentUser().isPresent()) event.forwardTo(HomeView.class);
    }

    @Override
    protected void onAttach(AttachEvent event) {
        GoogleSignIn.renderButton(event.getUI());
    }
}
