package com.stockpulse.marketdata.provider;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import java.time.LocalDate;
import java.util.List;

/**
 * A source of market data. The rest of the application talks only to this
 * interface, so a data vendor can be replaced by adding one implementation
 * and changing {@code stockpulse.market-data.provider}.
 *
 * <p>Implementations return what the source has, unaltered. Checking the data,
 * storing it and coping with gaps is the caller's job, done once for all providers.
 */
public interface MarketDataProvider {

    /** Stable id, used in configuration and stored with every row obtained from the provider. */
    String id();

    ProviderCapabilities capabilities();

    /**
     * The stocks currently listed on an exchange.
     *
     * @throws MarketDataException when the list cannot be obtained
     */
    List<InstrumentInfo> listInstruments(Exchange exchange);

    /**
     * Completed daily candles of a stock for a date range, both ends included.
     * Days without trading are absent from the result; an empty list is a valid answer.
     *
     * @throws MarketDataException when the data cannot be obtained
     */
    List<Candle> dailyCandles(Exchange exchange, String symbol, LocalDate from, LocalDate to);
}
