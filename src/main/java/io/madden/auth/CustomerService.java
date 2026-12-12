package io.madden.auth;

import io.madden.order.OrderRepository;
import io.madden.order.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin-side customer management: look people up and block or unblock them. Role is re-checked here. */
@Service
public class CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

    /** A customer plus what they have bought (paid orders only). */
    public record Row(Customer customer, long orders, long spent) {}

    private final CustomerRepository customers;
    private final OrderRepository orders;

    public CustomerService(CustomerRepository customers, OrderRepository orders) {
        this.customers = customers;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public List<Row> list(AdminAccount actor, String query) {
        requireAllowed(actor);
        String q = query == null ? "" : query.trim().replace("%", "").replace("_", "");
        List<Customer> found = q.isEmpty() ? customers.findTop200ByOrderByLastLoginAtDesc()
                                           : customers.search(q, PageRequest.of(0, 200));
        Map<String, long[]> totals = new HashMap<>();
        for (Object[] r : orders.paidTotalsByCustomer(OrderStatus.PAID)) {
            totals.put((String) r[0], new long[]{((Number) r[1]).longValue(), ((Number) r[2]).longValue()});
        }
        return found.stream().map(c -> {
            long[] t = totals.getOrDefault(c.getGoogleSub(), new long[]{0, 0});
            return new Row(c, t[0], t[1]);
        }).toList();
    }

    @Transactional
    public void setBlocked(AdminAccount actor, Long id, boolean blocked, String reason) {
        requireAllowed(actor);
        Customer c = customers.findById(id).orElseThrow(() -> new IllegalArgumentException("Customer not found."));
        if (blocked) {
            String r = reason == null ? "" : reason.trim();
            if (r.length() < 3) throw new IllegalArgumentException("Give a short reason (it is kept for your records).");
            if (r.length() > 300) throw new IllegalArgumentException("Keep the reason under 300 characters.");
            c.block(r, actor.getEmail());
            log.info("CUSTOMER BLOCKED: {} by {} ({})", c.getEmail(), actor.getEmail(), r);
        } else {
            c.unblock();
            log.info("CUSTOMER UNBLOCKED: {} by {}", c.getEmail(), actor.getEmail());
        }
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(String googleSub) {
        return customers.findByGoogleSub(googleSub).map(Customer::isBlocked).orElse(false);
    }

    private static void requireAllowed(AdminAccount actor) {
        if (actor == null || !actor.isEnabled() || !actor.getRole().canManageCustomers())
            throw new SecurityException("You are not allowed to manage customers.");
    }
}
