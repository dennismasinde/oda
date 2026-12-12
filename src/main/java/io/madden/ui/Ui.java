package io.madden.ui;

import com.vaadin.flow.component.html.Span;
import io.madden.order.OrderStatus;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class Ui {
    private Ui() {}

    static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.of("Africa/Nairobi"));

    static Span statusPill(OrderStatus status) {
        Span s = new Span(switch (status) {
            case PAID -> "Paid";
            case PENDING_PAYMENT -> "Awaiting payment";
            case CANCELLED -> "Cancelled";
        });
        s.addClassNames("status-pill", status.name().toLowerCase().replace('_', '-'));
        return s;
    }
}
