package io.madden.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import io.madden.auth.AdminAccount;
import io.madden.order.CustomerOrder;
import io.madden.order.OrderService;
import java.util.List;
import java.util.function.Supplier;

/**
 * The dialogs for sending an order out and recording how the delivery went, shared by the rider's page and the order
 * board. The acting account is looked up when a button is pressed, so access that has ended meanwhile is caught.
 */
final class DeliveryDialogs {

    private static final List<String> FAILURE_REASONS = List.of(
            "Customer unreachable by phone",
            "Customer not available at the address",
            "Wrong or incomplete address",
            "Customer could not show valid ID, or is under age",
            "Customer appeared intoxicated",
            "Customer refused the goods",
            "Other");

    private DeliveryDialogs() {}

    /** Choose who delivers the order. Used to send it out, send it out again, and reassign. */
    static void dispatch(CustomerOrder o, Supplier<AdminAccount> actor, OrderService orders, Runnable done) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Send out " + o.getOrderNumber());
        List<AdminAccount> people = orders.deliveryPeople();
        ComboBox<AdminAccount> who = new ComboBox<>("Delivery person");
        who.setItems(people);
        who.setItemLabelGenerator(a -> a.getEmail() + " (" + a.getRole().label() + ")");
        who.setWidthFull();
        if (o.getAssignedTo() != null)
            people.stream().filter(a -> a.getEmail().equalsIgnoreCase(o.getAssignedTo())).findFirst().ifPresent(who::setValue);
        Paragraph where = new Paragraph("Deliver to " + o.getDeliveryAddress() + ", " + o.getDeliveryArea()
                + " · " + o.getCustomerName() + " · +" + o.getContactPhone());
        Paragraph help = new Paragraph(people.isEmpty()
                ? "No one can deliver yet. Add an administrator with the Delivery role under Administrators."
                : "The delivery person and the customer are told. The rider must check the customer's ID before handing over.");
        help.addClassName("muted");
        d.add(new Div(where, who, help));
        Button confirm = new Button("Send out", e -> {
            try {
                if (who.getValue() == null) throw new IllegalArgumentException("Choose a delivery person.");
                orders.dispatch(actor.get(), o.getOrderNumber(), who.getValue().getEmail());
                d.close();
                Notification.show("Order sent out");
                done.run();
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }

    /** Hand-over: alcohol is only handed to someone whose ID has been checked, so the rider must confirm it. */
    static void delivered(CustomerOrder o, int minAge, Supplier<AdminAccount> actor, OrderService orders, Runnable done) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delivered: " + o.getOrderNumber());
        Paragraph p1 = new Paragraph("Check the customer's photo ID (national ID, passport or driving licence) before handing over any alcohol. "
                + "At checkout they gave a date of birth of " + (o.getCustomerDob() == null ? "(none recorded)" : o.getCustomerDob().toString())
                + ". It must match their ID, and they must be " + minAge + " or over.");
        Paragraph p2 = new Paragraph("If they cannot show valid ID, or look intoxicated, do not hand the order over. Choose \"Couldn't deliver\" instead.");
        p2.addClassName("muted");
        Checkbox sure = new Checkbox("I checked a valid photo ID and the customer is " + minAge + " or over");
        TextField note = new TextField("Received by (optional)");
        note.setWidthFull();
        note.setMaxLength(200);
        d.add(new Div(p1, p2, sure, note));
        Button confirm = new Button("Mark as delivered", e -> {
            if (!sure.getValue()) {
                Notification.show("Tick the box once you have checked their ID.", 3000, Notification.Position.MIDDLE);
                return;
            }
            try {
                orders.markDelivered(actor.get(), o.getOrderNumber(), note.getValue(), true);
                d.close();
                Notification.show("Marked as delivered");
                done.run();
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }

    static void failed(CustomerOrder o, Supplier<AdminAccount> actor, OrderService orders, Runnable done) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Delivery failed: " + o.getOrderNumber());
        ComboBox<String> reason = new ComboBox<>("What went wrong?");
        reason.setItems(FAILURE_REASONS);
        reason.setWidthFull();
        TextField detail = new TextField("Details");
        detail.setWidthFull();
        detail.setMaxLength(150);
        detail.setHelperText("Required when the reason is Other.");
        Paragraph help = new Paragraph("The shop will see this and can send the order out again. The order is not handed over.");
        help.addClassName("muted");
        d.add(new Div(reason, detail, help));
        Button confirm = new Button("Mark as failed", e -> {
            try {
                String why = reason.getValue();
                String extra = detail.getValue() == null ? "" : detail.getValue().trim();
                if (why == null) throw new IllegalArgumentException("Choose what went wrong.");
                if ("Other".equals(why) && extra.isEmpty()) throw new IllegalArgumentException("Describe what went wrong.");
                orders.markDeliveryFailed(actor.get(), o.getOrderNumber(), extra.isEmpty() ? why : why + " - " + extra);
                d.close();
                Notification.show("Delivery recorded as failed");
                done.run();
            } catch (Exception ex) { fail(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        d.getFooter().add(new Button("Cancel", e -> d.close()), confirm);
        d.open();
    }

    static void fail(Exception ex) {
        Notification.show(ex.getMessage() == null ? "Something went wrong." : ex.getMessage(), 4000, Notification.Position.MIDDLE);
    }
}
