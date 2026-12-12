package io.madden.cart;

import io.madden.catalog.Product;

import java.util.List;

public record PricedCart(List<PricedLine> lines, long subtotal, List<String> issues, List<Long> unavailableIds) {

    public record PricedLine(Product item, int quantity, long unitPrice) {
        public long lineTotal() { return unitPrice * quantity; }
    }

    public boolean isEmpty() { return lines.isEmpty(); }
    public boolean hasIssues() { return !issues.isEmpty(); }
}
