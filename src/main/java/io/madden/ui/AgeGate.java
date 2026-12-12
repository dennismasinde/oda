package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.server.VaadinSession;

/**
 * "Are you old enough?" screen shown once per browser session. It is a courtesy gate, not the legal check:
 * the date of birth typed at checkout is what the server validates, and staff check ID at handover.
 * The dialog cannot be dismissed with Esc or a click outside.
 */
final class AgeGate {
    private static final String SESSION_KEY = "oda.age.confirmed";

    private AgeGate() {}

    static void ensure(UI ui, int minAge) {
        VaadinSession session = VaadinSession.getCurrent();
        if (session == null || Boolean.TRUE.equals(session.getAttribute(SESSION_KEY))) return;

        Dialog dialog = new Dialog();
        dialog.setCloseOnEsc(false);
        dialog.setCloseOnOutsideClick(false);
        dialog.setModal(true);
        dialog.setWidth("min(92vw, 28rem)");

        H2 title = new H2("Are you " + minAge + " or over?");
        title.addClassName("age-gate-title");
        Paragraph copy = new Paragraph("This shop sells alcohol. You must be " + minAge + " or over to browse and buy.");
        copy.addClassName("muted");

        Button yes = new Button("Yes, I'm " + minAge + " or over", e -> {
            session.setAttribute(SESSION_KEY, Boolean.TRUE);
            dialog.close();
        });
        yes.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button no = new Button("No, I'm under " + minAge, e -> {
            dialog.removeAll();
            H2 sorry = new H2("Sorry, we can't let you in");
            sorry.addClassName("age-gate-title");
            Paragraph why = new Paragraph("You must be " + minAge + " or over to use this shop. Come back when you are.");
            why.addClassName("muted");
            dialog.add(new Div(sorry, why));
        });
        Div actions = new Div(yes, no);
        actions.addClassName("age-gate-actions");

        dialog.add(new Div(title, copy, actions));
        dialog.open();
    }
}
