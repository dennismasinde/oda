package io.madden.order;

public enum FulfilmentType {
    DELIVERY("Delivery"), PICKUP("Pickup");

    private final String label;
    FulfilmentType(String label) { this.label = label; }
    public String label() { return label; }
}
