package com.example.stockmarket.analytics.data;

/**
 * A source of quote + price history for one symbol.
 * Implementations: {@link TwelveDataSource} (live) and {@link DemoMarketDataSource} (simulated).
 */
public interface MarketDataSource {

    /** "TWELVE_DATA" or "DEMO" - reported in every response so demo data is never mistaken for live data. */
    String name();

    /** Latest quote plus {@code outputSize} bars of price history, oldest first. */
    MarketData fetch(String symbol, String interval, int outputSize);
}
