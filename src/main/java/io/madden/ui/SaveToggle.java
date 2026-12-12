package io.madden.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import io.madden.library.LibraryService;

/** Heart button that saves a product for later. Guests are sent to sign in first. */
final class SaveToggle extends Div {

    /**
     * @param sub      the signed-in customer's key, or null for a guest
     * @param onChange runs after a save or unsave (may be null)
     */
    SaveToggle(LibraryService library, String sub, long productId, boolean saved, Runnable onChange) {
        addClassName("save-toggle");
        getElement().setAttribute("role", "button");
        getElement().setAttribute("tabindex", "0");
        render(saved);

        Runnable toggle = () -> {
            if (sub == null) {
                UI.getCurrent().navigate(SignInView.class);
                return;
            }
            boolean now = library.toggleSaved(sub, productId);
            render(now);
            Notification.show(now ? "Saved for later" : "Removed from saved", 1800, Notification.Position.BOTTOM_START);
            if (onChange != null) onChange.run();
        };
        addClickListener(e -> toggle.run());
        getElement().addEventListener("keydown", e -> toggle.run())
                .setFilter("event.key === 'Enter' || event.key === ' '");
    }

    private void render(boolean saved) {
        removeAll();
        add((saved ? VaadinIcon.HEART : VaadinIcon.HEART_O).create());
        setClassName("saved", saved);
        getElement().setAttribute("aria-pressed", String.valueOf(saved));
        getElement().setAttribute("aria-label", saved ? "Remove from saved" : "Save for later");
    }
}
