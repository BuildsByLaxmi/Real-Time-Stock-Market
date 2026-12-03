package com.example.stockmarket.analytics.data;

import com.example.stockmarket.analytics.model.PricePoint;
import com.example.stockmarket.analytics.model.StockQuote;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Deterministic simulated market data, used when no TWELVE_DATA_API_KEY is configured
 * (or analytics.demo-data=true). Same symbol table and formulas as the app's OfflineAnalytics,
 * so the app and the backend tell the same story in a demo. name() is "DEMO", and every
 * report and response is labelled accordingly.
 */
public class DemoMarketDataSource implements MarketDataSource {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE; // yyyy-MM-dd
    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** symbol -> name, exchange, currency, last price. Mirrors the app's OfflineAnalytics profiles. */
    private static final Map<String, String[]> PROFILES = Map.ofEntries(
            Map.entry("AAPL", new String[]{"Apple Inc.", "NASDAQ", "USD", "225.80"}),
            Map.entry("MSFT", new String[]{"Microsoft Corporation", "NASDAQ", "USD", "428.15"}),
            Map.entry("GOOGL", new String[]{"Alphabet Inc.", "NASDAQ", "USD", "178.60"}),
            Map.entry("AMZN", new String[]{"Amazon.com Inc.", "NASDAQ", "USD", "201.40"}),
            Map.entry("META", new String[]{"Meta Platforms Inc.", "NASDAQ", "USD", "565.40"}),
            Map.entry("TSLA", new String[]{"Tesla, Inc.", "NASDAQ", "USD", "328.50"}),
            Map.entry("NVDA", new String[]{"NVIDIA Corporation", "NASDAQ", "USD", "135.20"}),
            Map.entry("NFLX", new String[]{"Netflix, Inc.", "NASDAQ", "USD", "720.10"}),
            Map.entry("TCS", new String[]{"Tata Consultancy Services", "NSE", "INR", "4120.50"}),
            Map.entry("INFY", new String[]{"Infosys Limited", "NSE", "INR", "1880.20"}),
            Map.entry("RELIANCE", new String[]{"Reliance Industries Ltd", "NSE", "INR", "2950.00"}),
            Map.entry("WIPRO", new String[]{"Wipro Limited", "NSE", "INR", "540.10"}),
            Map.entry("HDFCBANK", new String[]{"HDFC Bank Ltd", "NSE", "INR", "1745.00"}),
            Map.entry("TATAMOTORS", new String[]{"Tata Motors Limited", "NSE", "INR", "980.40"})
    );

    @Override
    public String name() {
        return "DEMO";
    }

    @Override
    public MarketData fetch(String symbol, String interval, int outputSize) {
        String[] profile = PROFILES.get(symbol);
        if (profile == null) {
            profile = new String[]{symbol, "", "USD",
                    Double.toString(50 + Math.floorMod(symbol.hashCode(), 450))};
        }
        double lastPrice = Double.parseDouble(profile[3]);

        // Seeded by the full request, so the same request always returns the same data.
        Random random = new Random((symbol + "|" + interval + "|" + outputSize).hashCode());
        double drift = (random.nextDouble() - 0.45) * 0.004;
        double volatility = 0.008 + random.nextDouble() * 0.02;

        // Walk backwards from the known last price, so the final close matches the profile exactly.
        double[] closes = new double[outputSize];
        long[] volumes = new long[outputSize];
        double close = lastPrice;
        for (int i = outputSize - 1; i >= 0; i--) {
            closes[i] = i == outputSize - 1 ? close : round(close);
            close = close / (1 + drift + random.nextGaussian() * volatility);
            volumes[i] = (long) (1_000_000 + random.nextDouble() * 40_000_000);
        }

        List<String> dates = timestamps(interval, outputSize);

        List<PricePoint> history = new ArrayList<>(outputSize);
        for (int i = 0; i < outputSize; i++) {
            double c = closes[i];
            double open = i > 0 ? closes[i - 1] : round(c * (1 + (random.nextDouble() - 0.5) * 0.01));
            double hi = Math.max(open, c);
            hi = hi + hi * random.nextDouble() * 0.01;
            double lo = Math.min(open, c);
            lo = lo - lo * random.nextDouble() * 0.01;
            history.add(new PricePoint(dates.get(i), open, hi, lo, c, volumes[i]));
        }

        double previousClose = outputSize > 1 ? closes[outputSize - 2] : round(lastPrice * 0.99);
        double change = round(lastPrice - previousClose);
        double percentChange = previousClose == 0 ? 0 : round(change / previousClose * 100);
        PricePoint last = history.get(outputSize - 1);
        StockQuote quote = new StockQuote(symbol, profile[0], profile[1], profile[2],
                lastPrice, change, percentChange,
                last.open(), last.high(), last.low(), previousClose, last.volume(),
                round(lastPrice * 1.15), round(lastPrice * 0.75));

        return new MarketData(quote, history);
    }

    /** Oldest first. Daily and slower intervals use "yyyy-MM-dd"; intraday uses "yyyy-MM-dd HH:mm:ss". */
    private static List<String> timestamps(String interval, int n) {
        List<String> out = new ArrayList<>(n);
        if ("1week".equals(interval)) {
            LocalDate end = LocalDate.now();
            for (int i = n - 1; i >= 0; i--) {
                out.add(end.minusWeeks(i).format(DAY));
            }
        } else if ("1month".equals(interval)) {
            LocalDate end = LocalDate.now();
            for (int i = n - 1; i >= 0; i--) {
                out.add(end.minusMonths(i).format(DAY));
            }
        } else if ("1day".equals(interval)) {
            LocalDate end = LocalDate.now();
            for (int i = n - 1; i >= 0; i--) {
                out.add(end.minusDays(i).format(DAY));
            }
        } else {
            long stepMinutes = switch (interval) {
                case "5min" -> 5;
                case "15min" -> 15;
                case "30min" -> 30;
                case "1h" -> 60;
                default -> 1;
            };
            LocalDateTime end = LocalDateTime.now();
            for (int i = n - 1; i >= 0; i--) {
                out.add(end.minusMinutes(stepMinutes * i).format(MINUTE));
            }
        }
        return out;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
