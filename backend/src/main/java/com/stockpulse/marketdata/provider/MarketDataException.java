package com.stockpulse.marketdata.provider;

/**
 * A provider could not deliver data.
 *
 * <p>{@code retryable} tells the caller whether trying again can help: yes for a
 * timeout or a rate limit, no for an unknown symbol or rejected credentials.
 */
public class MarketDataException extends RuntimeException {

    private final boolean retryable;

    public MarketDataException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public MarketDataException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
