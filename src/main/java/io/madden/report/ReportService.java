package io.madden.report;

import io.madden.ShopConfig;
import io.madden.catalog.ProductRepository;
import io.madden.order.CustomerOrder;
import io.madden.order.FulfilmentStatus;
import io.madden.order.OrderItem;
import io.madden.order.OrderRepository;
import io.madden.order.OrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** The numbers on the admin overview. Revenue counts PAID orders only, by the day they were paid (Nairobi time). */
@Service
public class ReportService {

    public record DayTotal(LocalDate day, long revenue, int orders) {}
    public record TopProduct(String name, int units, long revenue) {}
    public record Summary(long todayRevenue, int todayOrders, long weekRevenue, long monthRevenue,
                          int toFulfil, int awaitingPayment, int lowStock, int outOfStock,
                          List<DayTotal> last7, List<TopProduct> topProducts) {}

    private final OrderRepository orders;
    private final ProductRepository products;

    public ReportService(OrderRepository orders, ProductRepository products) {
        this.orders = orders;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        LocalDate today = ShopConfig.today();
        Instant since = today.minusDays(29).atStartOfDay(ShopConfig.ZONE).toInstant();
        List<CustomerOrder> paid = orders.findByStatusAndPaidAtGreaterThanEqual(OrderStatus.PAID, since);

        Map<LocalDate, long[]> byDay = new HashMap<>();
        Map<String, long[]> byProduct = new HashMap<>();
        for (CustomerOrder o : paid) {
            if (o.getPaidAt() == null) continue;
            LocalDate d = o.getPaidAt().atZone(ShopConfig.ZONE).toLocalDate();
            long[] t = byDay.computeIfAbsent(d, k -> new long[2]);
            t[0] += o.getTotal();
            t[1]++;
            for (OrderItem i : o.getItems()) {
                long[] p = byProduct.computeIfAbsent(i.getItemName(), k -> new long[2]);
                p[0] += i.getQuantity();
                p[1] += i.getLineTotal();
            }
        }

        List<DayTotal> last7 = new ArrayList<>();
        long week = 0, month = 0;
        for (int back = 29; back >= 0; back--) {
            LocalDate d = today.minusDays(back);
            long[] t = byDay.getOrDefault(d, new long[2]);
            month += t[0];
            if (back <= 6) { week += t[0]; last7.add(new DayTotal(d, t[0], (int) t[1])); }
        }
        long[] now = byDay.getOrDefault(today, new long[2]);

        List<TopProduct> top = byProduct.entrySet().stream()
                .map(e -> new TopProduct(e.getKey(), (int) e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingInt(TopProduct::units).reversed().thenComparing(TopProduct::name))
                .limit(5).toList();

        var low = products.findLowStock();
        int out = (int) low.stream().filter(p -> p.getStock() <= 0).count();
        return new Summary(now[0], (int) now[1], week, month,
                orders.findFulfilmentQueue(OrderStatus.PAID, FulfilmentStatus.COMPLETED).size(),
                (int) orders.countByStatus(OrderStatus.PENDING_PAYMENT),
                low.size() - out, out, last7, top);
    }
}
