package io.mindspice.sjbdc;

/**
 * A runtime exception wrapper for JDBC and mapping errors.
 */
public class SjException extends RuntimeException {
    public SjException(String message) {
        super(message);
    }

    public SjException(String message, Throwable cause) {
        super(message, cause);
    }
}
