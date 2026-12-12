package io.madden.payment;

import io.madden.ShopConfig;
import io.madden.auth.ShopUser;
import io.madden.inventory.InventoryService;
import io.madden.inventory.MovementType;
import io.madden.order.CustomerOrder;
import io.madden.order.OrderItem;
import io.madden.order.OrderNotifier;
import io.madden.order.OrderRepository;
import io.madden.order.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Starts payments and settles them. Pesapal's own status endpoint is the only source of
 * truth: the IPN, the browser callback and the confirmation page all call {@link #refresh}
 * with a tracking id, and nothing in the request itself is trusted.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    /** An unpaid attempt older than this is treated as abandoned. */
    static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(30);

    public enum AttemptState { NONE, IN_PROGRESS, ENDED }

    /** What we know after a status check. orderNumber is null when the reference is unknown to us. */
    public record Outcome(String orderNumber, Payment.Status paymentStatus, boolean orderPaid) {
        static Outcome unknown() { return new Outcome(null, null, false); }
    }

    private final PesapalClient pesapal;
    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final InventoryService inventory;
    private final TransactionTemplate tx;
    private final ShopConfig shop;
    private final OrderNotifier notifier;

    public PaymentService(PesapalClient pesapal, PaymentRepository payments, OrderRepository orders,
                          InventoryService inventory, PlatformTransactionManager txManager, ShopConfig shop,
                          OrderNotifier notifier) {
        this.pesapal = pesapal;
        this.payments = payments;
        this.orders = orders;
        this.inventory = inventory;
        this.tx = new TransactionTemplate(txManager);
        this.shop = shop;
        this.notifier = notifier;
    }

    /** Creates a payment attempt for the user's unpaid order and returns Pesapal's checkout URL. */
    public String startPayment(String orderNumber, ShopUser user) {
        CustomerOrder order = orders.findWithItemsByOrderNumber(orderNumber)
                .filter(o -> o.getCustomerSub().equals(user.googleSub()))
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) throw new IllegalStateException("This order is not awaiting payment.");

        String reference = order.getOrderNumber() + "-" + randomSuffix(6);
        Payment payment = payments.save(new Payment(reference, order, order.getTotal(), order.getCurrency()));
        try {
            PesapalNames.Parts name = PesapalNames.split(order.getCustomerName());
            var billing = new PesapalClient.BillingAddress(order.getCustomerEmail(), order.getContactPhone(),
                    name.first(), name.middle(), name.last(),
                    order.getDeliveryAddress() == null ? "Pickup" : order.getDeliveryAddress(),
                    order.getDeliveryArea() == null ? shop.region() : order.getDeliveryArea(), shop.region());
            var result = pesapal.submitOrder(new PesapalClient.SubmitRequest(reference, order.getCurrency(),
                    order.getTotal(), "Order " + order.getOrderNumber(), billing));
            payment.attachOrderTrackingId(result.orderTrackingId());
            payments.save(payment);
            return result.redirectUrl();
        } catch (RuntimeException e) {
            payment.markFailed();
            payments.save(payment);
            throw e;
        }
    }

    /** Asks Pesapal about a tracking id and settles our records to match. */
    public Outcome refresh(String orderTrackingId) {
        PesapalClient.StatusResult status = pesapal.getStatus(orderTrackingId); // network call, outside the transaction
        return tx.execute(st -> apply(orderTrackingId, status));
    }

    /** Re-checks every still-pending attempt of an order (used by the confirmation page). */
    public void refreshOrder(String orderNumber) {
        for (Payment p : payments.findByOrder_OrderNumberOrderByCreatedAtDesc(orderNumber)) {
            if (p.getStatus() == Payment.Status.PENDING && p.getOrderTrackingId() != null) {
                refresh(p.getOrderTrackingId());
            }
        }
    }

    /** Order number for a tracking id, from our own records only (no network). */
    public String orderNumberForTrackingId(String orderTrackingId) {
        return tx.execute(st -> payments.findByOrderTrackingId(orderTrackingId)
                .map(p -> p.getOrder().getOrderNumber()).orElse(null));
    }

    public AttemptState attemptState(String orderNumber) {
        if (payments.existsByOrder_OrderNumberAndStatusAndCreatedAtAfter(orderNumber, Payment.Status.PENDING,
                Instant.now().minus(ATTEMPT_WINDOW))) return AttemptState.IN_PROGRESS;
        return payments.findByOrder_OrderNumberOrderByCreatedAtDesc(orderNumber).isEmpty() ? AttemptState.NONE : AttemptState.ENDED;
    }

    public String confirmationCode(String orderNumber) {
        return payments.findByOrder_OrderNumberOrderByCreatedAtDesc(orderNumber).stream()
                .filter(p -> p.getStatus() == Payment.Status.SUCCEEDED)
                .map(Payment::getConfirmationCode).findFirst().orElse(null);
    }

    private Outcome apply(String trackingId, PesapalClient.StatusResult s) {
        if (s.merchantReference().isBlank()) return Outcome.unknown();
        // Lock the order first, then the payment (the same order cancel/expiry uses), so they can't interleave.
        orders.lockByPaymentTxRef(s.merchantReference());
        Payment p = payments.findForUpdateByTxRef(s.merchantReference()).orElse(null);
        if (p == null) {
            log.warn("Pesapal status for a reference we have no payment for: reference={} trackingId={}", s.merchantReference(), trackingId);
            return Outcome.unknown();
        }
        CustomerOrder order = p.getOrder();
        if (p.getOrderTrackingId() == null) p.attachOrderTrackingId(trackingId);
        else if (!p.getOrderTrackingId().equals(trackingId)) {
            log.warn("Tracking id does not match our record: reference={} expected={} got={}", p.getTxRef(), p.getOrderTrackingId(), trackingId);
            return new Outcome(order.getOrderNumber(), p.getStatus(), order.getStatus() == OrderStatus.PAID);
        }

        String desc = s.statusDescription().toUpperCase(Locale.ROOT);
        if ("COMPLETED".equals(desc)) {
            // COMPLETED from Pesapal is authoritative, even for an attempt we had earlier marked failed/expired.
            if (p.getStatus() != Payment.Status.SUCCEEDED && p.getStatus() != Payment.Status.AMOUNT_MISMATCH) settle(p, order, s);
        } else if (p.getStatus() == Payment.Status.PENDING) {
            if ("FAILED".equals(desc) || "REVERSED".equals(desc)) {
                p.markFailed();
                notifier.paymentFailed(order);
                log.info("Payment FAILED (pesapal {}): reference={}", desc, p.getTxRef());
            } else if ("INVALID".equals(desc) && p.getCreatedAt().isBefore(Instant.now().minus(ATTEMPT_WINDOW))) {
                // INVALID also means "customer hasn't paid yet", so only give up on old attempts.
                p.markFailed();
                log.info("Payment attempt expired unpaid: reference={}", p.getTxRef());
            }
        } else if ("REVERSED".equals(desc) && p.getStatus() == Payment.Status.SUCCEEDED) {
            log.error("MANUAL ACTION: Pesapal reversed a payment we had settled: reference={} order={}", p.getTxRef(), order.getOrderNumber());
        }
        return new Outcome(order.getOrderNumber(), p.getStatus(), order.getStatus() == OrderStatus.PAID);
    }

    private void settle(Payment p, CustomerOrder order, PesapalClient.StatusResult s) {
        boolean amountOk = s.amount() != null && s.amount().compareTo(BigDecimal.valueOf(p.getAmount())) == 0;
        boolean currencyOk = p.getCurrency().equalsIgnoreCase(s.currency());
        if (!amountOk || !currencyOk) {
            p.markAmountMismatch(s.confirmationCode());
            log.error("MANUAL ACTION: amount/currency mismatch, order NOT marked paid: reference={} expected={} {} actual={} {}",
                    p.getTxRef(), p.getAmount(), p.getCurrency(), s.amount(), s.currency());
            return;
        }
        p.markSucceeded(s.confirmationCode());
        switch (order.getStatus()) {
            case PENDING_PAYMENT -> {
                // Stock was reserved when the order was placed.
                order.markPaid();
                notifier.paymentReceived(order);
                log.info("Order PAID: order={} reference={} amount={} {}", order.getOrderNumber(), p.getTxRef(), p.getAmount(), p.getCurrency());
            }
            case CANCELLED -> {
                // The shopper paid after the order was cancelled/expired and its stock released. We hold their
                // money, so honour the order and take the stock again (it may go negative if it was sold meanwhile).
                order.markPaid();
                notifier.paymentReceived(order);
                for (OrderItem item : order.getItems()) {
                    inventory.forceRemove(item.getItemId(), item.getQuantity(), MovementType.LATE_PAYMENT, order.getOrderNumber(), "system");
                }
                log.error("MANUAL ACTION: payment arrived for a cancelled/expired order; marked PAID and stock re-taken (check for negative stock): order={} reference={}",
                        order.getOrderNumber(), p.getTxRef());
            }
            case PAID -> log.error("MANUAL ACTION: duplicate payment for an already-settled order (refund may be needed): order={} reference={}",
                    order.getOrderNumber(), p.getTxRef());
        }
    }

    private static String randomSuffix(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
        return sb.toString();
    }
}
