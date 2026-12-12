package io.madden.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;

/** The standard page header: eyebrow, title and subtitle. */
final class PageHeading {
    private PageHeading() {}

    static Div of(String eyebrow, String title, String subtitle) {
        Span e = new Span(eyebrow);
        e.addClassName("eyebrow");
        H1 t = new H1(title);
        t.addClassName("page-title");
        Div block = new Div(e, t);
        if (subtitle != null) {
            Paragraph s = new Paragraph(subtitle);
            s.addClassName("page-subtitle");
            block.add(s);
        }
        block.addClassName("page-heading");
        return block;
    }
}
