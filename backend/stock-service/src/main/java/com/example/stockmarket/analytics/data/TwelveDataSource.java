package com.example.stockmarket.analytics.data;

import com.example.stockmarket.analytics.model.PricePoint;
import com.example.stockmarket.analytics.model.StockQuote;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live market data from Twelve Data (https://api.twelvedata.com).
 * Each fetch costs 2 API requests (quote + time_series); the free plan allows about
 * 8 requests per minute, so AnalyticsService caches results for 60 seconds.
 * The API key comes from the TWELVE_DATA_API_KEY environment variable, never from code.
 */
public class TwelveDataSource implements MarketDataSource {

    private static final String BASE_URL = "https://api.twelvedata.com";

    private final RestTemplate restTemplate;
    private final String apiKey;
    private final ObjectMapper mapper = new ObjectMapper();

    public TwelveDataSource(RestTemplate restTemplate, String apiKey) {
        this.restTemplate = restTemplate;
        this.apiKey = apiKey;
    }

    @Override
    public String name() {
        return "TWELVE_DATA";
    }

    @Override
    public MarketData fetch(String symbol, String interval, int outputSize) {
        JsonNode quoteJson = getJson(BASE_URL + "/quote?symbol=" + symbol + "&apikey=" + apiKey, symbol);
        JsonNode seriesJson = getJson(BASE_URL + "/time_series?symbol=" + symbol
                + "&interval=" + interval + "&outputsize=" + outputSize + "&apikey=" + apiKey, symbol);

        StockQuote quote = parseQuote(symbol, quoteJson);

        JsonNode values = seriesJson.path("values");
        if (!values.isArray() || values.isEmpty()) {
            throw new MarketDataException(HttpStatus.BAD_GATEWAY,
                    "Market-data provider returned no price history for " + symbol);
        }
        List<PricePoint> history = new ArrayList<>(values.size());
        for (int i = values.size() - 1; i >= 0; i--) { // Twelve Data sends newest first
            JsonNode v = values.get(i);
            history.add(new PricePoint(
                    v.path("datetime").asText(""),
                    dbl(v, "open"), dbl(v, "high"), dbl(v, "low"), dbl(v, "close"),
                    lng(v, "volume")));
        }
        return new MarketData(quote, history);
    }

    private JsonNode getJson(String url, String symbol) {
        String body;
        try {
            body = restTemplate.getForObject(url, String.class);
        } catch (ResourceAccessException e) {
            throw new MarketDataException(HttpStatus.BAD_GATEWAY,
                    "Market-data provider is unavailable. Check the internet connection and try again.", e);
        }
        JsonNode root;
        try {
            root = mapper.readTree(body == null ? "" : body);
        } catch (Exception e) {
            throw new MarketDataException(HttpStatus.BAD_GATEWAY,
                    "Market-data provider returned an unreadable response.", e);
        }
        // Twelve Data reports errors as {"status":"error","code":...,"message":"..."} with HTTP 200
        if (root.has("code") && root.has("message")) {
            String msg = root.path("message").asText("market data error");
            int code = root.path("code").asInt(0);
            String lower = msg.toLowerCase(Locale.ROOT);
            if (code == 429 || lower.contains("rate limit") || lower.contains("api credits")
                    || lower.contains("too many")) {
                throw new MarketDataException(HttpStatus.TOO_MANY_REQUESTS,
                        "Market-data rate limit hit - wait a minute and try again.");
            }
            if (lower.contains("not found") || lower.contains("invalid symbol") || lower.contains("no data")) {
                throw new MarketDataException(HttpStatus.NOT_FOUND, "Unknown symbol '" + symbol + "'");
            }
            throw new MarketDataException(HttpStatus.BAD_GATEWAY, "Market-data provider error: " + msg);
        }
        return root;
    }

    private static StockQuote parseQuote(String symbol, JsonNode q) {
        JsonNode week52 = q.path("fifty_two_week");
        Double hi52 = week52.isObject() ? dblObj(week52, "high") : null;
        Double lo52 = week52.isObject() ? dblObj(week52, "low") : null;
        return new StockQuote(
                q.path("symbol").asText(symbol),
                q.path("name").asText(symbol),
                q.path("exchange").asText(""),
                q.path("currency").asText(""),
                dbl(q, "close"), dbl(q, "change"), dbl(q, "percent_change"),
                dbl(q, "open"), dbl(q, "high"), dbl(q, "low"),
                dbl(q, "previous_close"), lng(q, "volume"),
                hi52, lo52);
    }

    // Twelve Data sends numbers as JSON strings ("close":"225.80"), so parse defensively.

    private static double dbl(JsonNode node, String field) {
        String text = node.path(field).asText(null);
        return parseDouble(text);
    }

    private static Double dblObj(JsonNode node, String field) {
        String text = node.path(field).asText(null);
        return text == null || text.isBlank() ? null : parseDouble(text);
    }

    private static long lng(JsonNode node, String field) {
        String text = node.path(field).asText(null);
        if (text == null || text.isBlank()) {
            return 0;
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return (long) parseDouble(text);
        }
    }

    private static double parseDouble(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
