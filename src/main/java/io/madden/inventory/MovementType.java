package io.madden.inventory;

public enum MovementType {
    INITIAL("Opening stock"),
    RESTOCK("Stock received"),
    ADJUSTMENT("Stock count correction"),
    WRITE_OFF("Breakage / write-off"),
    ONLINE_RESERVED("Online order placed"),
    ONLINE_RELEASED("Online order cancelled / expired"),
    LATE_PAYMENT("Payment arrived after order was cancelled");

    private final String label;
    MovementType(String label) { this.label = label; }
    public String label() { return label; }
}
