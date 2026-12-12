package io.madden.order;

import io.madden.payment.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Online orders reserve stock when they are placed. If nobody pays, this releases the
 * reservation so the goods can be sold again. Before cancelling an order it asks Pesapal
 * whether a payment arrived after all; if Pesapal can't be reached the order is left alone
 * until the next run.
 */
@Service
public class OrderExpiryService {

    private static final Logger log = LoggerFactory.getLogger(OrderExpiryService.class);
    static final Duration MAX_UNPAID = Duration.ofMinutes(60);

    private final OrderRepository orders;
    private final OrderService orderService;
    private final PaymentService payments;

    public OrderExpiryService(OrderRepository orders, OrderService orderService, PaymentService payments) {
        this.orders = orders;
        this.orderService = orderService;
        this.payments = payments;
    }

    @Scheduled(fixedDelay = 5, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void expireUnpaidOrders() {
        List<String> stale = orders.findOrderNumbersByStatusAndCreatedAtBefore(
                OrderStatus.PENDING_PAYMENT, Instant.now().minus(MAX_UNPAID));
        for (String number : stale) {
            try {
                payments.refreshOrder(number);                       // settles it if it was paid after all
                if (payments.attemptState(number) == PaymentService.AttemptState.IN_PROGRESS) continue;
                orderService.cancelPending(number, "system: unpaid order expired");
                log.info("Unpaid order expired and stock released: order={}", number);
            } catch (IllegalStateException e) {
                // no longer awaiting payment (it was paid or cancelled in the meantime)
            } catch (RuntimeException e) {
                log.warn("Could not expire order {} this round: {}", number, e.toString());
            }
        }
    }
}
