package com.stockpulse.marketdata.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.marketdata.provider.MarketDataException;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.marketdata.repository.StockPriceWriter;
import com.stockpulse.marketdata.repository.StockPriceWriter.WriteResult;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.support.TestFixtures;
import com.stockpulse.support.TestFixtures.MutableClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockPriceSyncerTest {

    // June 2026: the 8th is a Monday, the 12th a Friday.
    private static final LocalDate MONDAY = LocalDate.of(2026, 6, 8);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 6, 12);
    private static final Instant NOW = Instant.parse("2026-06-12T12:00:00Z");
    private static final long STOCK_ID = 42L;

    @Mock
    private StockPriceRepository priceRepository;
    @Mock
    private StockPriceWriter priceWriter;
    @Mock
    private TradingCalendarService calendar;
    @Mock
    private MarketDataProvider provider;
    @Mock
    private Stock stock;

    private StockPriceSyncer syncer;

    @BeforeEach
    void setUp() {
        when(stock.getId()).thenReturn(STOCK_ID);
        when(stock.getSymbol()).thenReturn("INFY");
        when(stock.getExchange()).thenReturn(Exchange.NSE);
        when(provider.id()).thenReturn("test-provider");
        when(priceWriter.upsert(anyLong(), any(), anyList(), any(), any(), any())).thenAnswer(
                call -> new WriteResult(call.<List<Candle>>getArgument(2).size(), 0));
        when(calendar.tradingDays(any(), any(), any())).thenReturn(Set.of());
        when(priceRepository.findTradeDates(anyLong(), any(), any(), any())).thenReturn(List.of());
        syncer = new StockPriceSyncer(priceRepository, priceWriter, calendar, new MutableClock(NOW),
                TestFixtures.properties());
    }

    @Test
    void storesTheCandlesOfTheRequestedRange() {
        List<Candle> candles = List.of(candle(MONDAY), candle(MONDAY.plusDays(1)));
        when(provider.dailyCandles(Exchange.NSE, "INFY", MONDAY, FRIDAY)).thenReturn(candles);

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.success()).isTrue();
        assertThat(result.inserted()).isEqualTo(2);
        verify(priceWriter).upsert(STOCK_ID, Timeframe.DAILY, candles, "test-provider", "sync:1", NOW);
    }

    @Test
    void continuesFromTheDayAfterTheLastStoredCandle() {
        when(priceRepository.findLastTradeDate(STOCK_ID, Timeframe.DAILY)).thenReturn(Optional.of(MONDAY.plusDays(1)));
        when(provider.dailyCandles(any(), any(), any(), any())).thenReturn(List.of());

        syncer.sync(stock, provider, null, FRIDAY, "sync:1");

        verify(provider).dailyCandles(Exchange.NSE, "INFY", MONDAY.plusDays(2), FRIDAY);
    }

    @Test
    void loadsTheInitialHistoryForAStockWithoutPrices() {
        when(priceRepository.findLastTradeDate(STOCK_ID, Timeframe.DAILY)).thenReturn(Optional.empty());
        when(provider.dailyCandles(any(), any(), any(), any())).thenReturn(List.of());

        syncer.sync(stock, provider, null, FRIDAY, "sync:1");

        // TestFixtures configures 30 days of initial history.
        verify(provider).dailyCandles(Exchange.NSE, "INFY", FRIDAY.minusDays(30), FRIDAY);
    }

    @Test
    void doesNotCallTheProviderWhenTheHistoryIsAlreadyUpToDate() {
        when(priceRepository.findLastTradeDate(STOCK_ID, Timeframe.DAILY)).thenReturn(Optional.of(FRIDAY));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, null, FRIDAY, "sync:1");

        assertThat(result).isEqualTo(new StockPriceSyncer.Result(true, 0, 0, 0, 0, null));
        verify(provider, never()).dailyCandles(any(), any(), any(), any());
    }

    @Test
    void retriesATemporaryFailureAndThenSucceeds() {
        when(provider.dailyCandles(any(), any(), any(), any()))
                .thenThrow(new MarketDataException("timeout", true))
                .thenThrow(new MarketDataException("rate limited", true))
                .thenReturn(List.of(candle(MONDAY)));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.success()).isTrue();
        assertThat(result.inserted()).isEqualTo(1);
        verify(provider, times(3)).dailyCandles(any(), any(), any(), any());
    }

    @Test
    void givesUpAfterTheConfiguredNumberOfAttempts() {
        when(provider.dailyCandles(any(), any(), any(), any())).thenThrow(new MarketDataException("timeout", true));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isEqualTo("INFY: timeout");
        verify(provider, times(3)).dailyCandles(any(), any(), any(), any());
        verify(priceWriter, never()).upsert(anyLong(), any(), anyList(), any(), any(), any());
    }

    @Test
    void doesNotRetryAPermanentFailure() {
        when(provider.dailyCandles(any(), any(), any(), any()))
                .thenThrow(new MarketDataException("unknown symbol", false));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.success()).isFalse();
        verify(provider, times(1)).dailyCandles(any(), any(), any(), any());
    }

    @Test
    void storesOnlyValidCandlesAndCountsTheRejectedOnes() {
        Candle good = candle(MONDAY);
        Candle highBelowLow = new Candle(MONDAY.plusDays(1), bd("100"), bd("90"), bd("95"), bd("92"), 10);
        Candle notOverYet = candle(FRIDAY.plusDays(3));
        when(provider.dailyCandles(any(), any(), any(), any())).thenReturn(List.of(good, highBelowLow, notOverYet));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        ArgumentCaptor<List<Candle>> stored = ArgumentCaptor.captor();
        verify(priceWriter).upsert(eq(STOCK_ID), any(), stored.capture(), any(), any(), any());
        assertThat(stored.getValue()).containsExactly(good);
        assertThat(result.rejected()).isEqualTo(2);
        assertThat(result.success()).isTrue();
    }

    @Test
    void countsTradingDaysThatStillHaveNoCandle() {
        when(provider.dailyCandles(any(), any(), any(), any())).thenReturn(List.of(candle(MONDAY)));
        when(calendar.tradingDays(Exchange.NSE, MONDAY, FRIDAY)).thenReturn(Set.of(
                MONDAY, MONDAY.plusDays(1), MONDAY.plusDays(2), MONDAY.plusDays(3), FRIDAY));
        when(priceRepository.findTradeDates(STOCK_ID, Timeframe.DAILY, MONDAY, FRIDAY))
                .thenReturn(List.of(MONDAY, MONDAY.plusDays(1)));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.missing()).isEqualTo(3);
    }

    @Test
    void aFailureWhileStoringIsReportedNotThrown() {
        when(provider.dailyCandles(any(), any(), any(), any())).thenReturn(List.of(candle(MONDAY)));
        when(priceWriter.upsert(anyLong(), any(), anyList(), any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));

        StockPriceSyncer.Result result = syncer.sync(stock, provider, MONDAY, FRIDAY, "sync:1");

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isEqualTo("INFY: database unavailable");
    }

    private static Candle candle(LocalDate date) {
        return new Candle(date, bd("100"), bd("105"), bd("98"), bd("103"), 1_000);
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
