package io.madden.cart;

import io.madden.cart.PricedCart.PricedLine;
import io.madden.catalog.Product;
import io.madden.catalog.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Turns cart lines into authoritative prices and availability from the database. Unpublished or deleted
 * products drop out of the cart; sold-out or short-stocked ones are reported as issues.
 */
@Service
public class PricingService {

    private final ProductRepository products;

    public PricingService(ProductRepository products) { this.products = products; }

    @Transactional(readOnly = true)
    public PricedCart price(List<CartLine> cart) {
        Map<Long, Product> byId = new HashMap<>();
        for (Product p : products.findAllById(cart.stream().map(CartLine::itemId).toList())) byId.put(p.getId(), p);

        List<PricedLine> lines = new ArrayList<>();
        List<String> issues = new ArrayList<>();
        List<Long> unavailable = new ArrayList<>();
        long subtotal = 0;
        for (CartLine line : cart) {
            Product p = byId.get(line.itemId());
            if (p == null || !p.isActive()) { unavailable.add(line.itemId()); continue; }
            if (p.soldOutNow()) {
                issues.add(p.getName() + " is out of stock.");
            } else if (line.quantity() > p.getStock()) {
                issues.add("Only " + p.getStock() + " of " + p.getName() + " left.");
            }
            lines.add(new PricedLine(p, line.quantity(), p.getPrice()));
            subtotal += p.getPrice() * line.quantity();
        }
        return new PricedCart(lines, subtotal, issues, unavailable);
    }
}
