package io.madden.payment;

public class PesapalException extends RuntimeException {
    public PesapalException(String message) { super(message); }
    public PesapalException(String message, Throwable cause) { super(message, cause); }
}
