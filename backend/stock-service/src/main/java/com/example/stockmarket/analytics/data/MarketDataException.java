package com.example.stockmarket.analytics.data;

import org.springframework.http.HttpStatus;

/**
 * A market-data failure that maps to an HTTP status:
 * 404 unknown symbol, 429 rate limit hit, 502 provider unavailable.
 * Turned into { "error": "message" } by AnalyticsExceptionHandler.
 */
public class MarketDataException extends RuntimeException {

    private final HttpStatus status;

    public MarketDataException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public MarketDataException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
