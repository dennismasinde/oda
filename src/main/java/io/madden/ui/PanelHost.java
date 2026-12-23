package io.madden.ui;

import com.vaadin.flow.component.Component;
import java.util.Map;

/** What an admin panel may ask of the page that hosts it. */
interface PanelHost {
    /** Rebuilds the section that is currently open. */
    void refresh();
    /** Switches to another section (ignored if the person's role may not open it). */
    void show(String section);
    /** Puts a button at the top right of the page header. The header's buttons are cleared each time a section opens. */
    void headerAction(Component action);
    /** Filters, pages and the like. Kept while a section is rebuilt after an action, so a save does not reset the list. */
    Map<String, Object> state();
}
