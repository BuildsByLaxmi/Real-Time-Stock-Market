package com.example.stockmarket.analytics.data;

import com.example.stockmarket.analytics.model.PricePoint;
import com.example.stockmarket.analytics.model.StockQuote;

import java.util.List;

/** Raw market data for one symbol: the latest quote plus its price history (oldest first). */
public record MarketData(StockQuote quote, List<PricePoint> history) {

    public MarketData {
        history = List.copyOf(history);
    }
}
