package io.madden.ui;

/** What an admin panel may ask of the page that hosts it. */
interface PanelHost {
    /** Rebuilds the section that is currently open. */
    void refresh();
    /** Switches to another section (ignored if the person's role may not open it). */
    void show(String section);
}
