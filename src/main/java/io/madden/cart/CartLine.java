package io.madden.cart;

import java.io.Serializable;

public record CartLine(long itemId, int quantity) implements Serializable {}
