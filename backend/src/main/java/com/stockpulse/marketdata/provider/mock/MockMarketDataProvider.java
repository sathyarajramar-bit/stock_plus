package com.stockpulse.marketdata.provider.mock;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.provider.InstrumentInfo;
import com.stockpulse.marketdata.provider.MarketDataException;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.marketdata.provider.ProviderCapabilities;
import com.stockpulse.marketdata.service.TradingCalendarService;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Serves generated sample data so the application can be developed and
 * demonstrated without a data licence.
 *
 * <p>The stock list uses real NSE symbols and company names, because screens
 * and searches are only meaningful with recognisable stocks. The prices and
 * volumes are invented (see {@link MockPriceGenerator}); the sector labels are
 * a simple grouping of our own, not an official classification; ISINs are left
 * out rather than guessed. Everything from this provider is stored with the
 * source "mock" and shown to users as sample data.
 */
@Component
public class MockMarketDataProvider implements MarketDataProvider {

    private static final String EQUITY_SERIES = "EQ";

    private static final List<InstrumentInfo> NSE_INSTRUMENTS = List.of(
            stock("ADANIPORTS", "Adani Ports and Special Economic Zone Ltd", "Infrastructure"),
            stock("ASIANPAINT", "Asian Paints Ltd", "Consumer Goods"),
            stock("AXISBANK", "Axis Bank Ltd", "Banking"),
            stock("BAJAJ-AUTO", "Bajaj Auto Ltd", "Automobile"),
            stock("BAJFINANCE", "Bajaj Finance Ltd", "Financial Services"),
            stock("BHARTIARTL", "Bharti Airtel Ltd", "Telecom"),
            stock("CIPLA", "Cipla Ltd", "Pharmaceuticals"),
            stock("COALINDIA", "Coal India Ltd", "Energy"),
            stock("DRREDDY", "Dr. Reddy's Laboratories Ltd", "Pharmaceuticals"),
            stock("HCLTECH", "HCL Technologies Ltd", "Information Technology"),
            stock("HDFCBANK", "HDFC Bank Ltd", "Banking"),
            stock("HINDUNILVR", "Hindustan Unilever Ltd", "Consumer Goods"),
            stock("ICICIBANK", "ICICI Bank Ltd", "Banking"),
            stock("INFY", "Infosys Ltd", "Information Technology"),
            stock("ITC", "ITC Ltd", "Consumer Goods"),
            stock("JSWSTEEL", "JSW Steel Ltd", "Metals"),
            stock("KOTAKBANK", "Kotak Mahindra Bank Ltd", "Banking"),
            stock("LT", "Larsen & Toubro Ltd", "Infrastructure"),
            stock("M&M", "Mahindra & Mahindra Ltd", "Automobile"),
            stock("MARUTI", "Maruti Suzuki India Ltd", "Automobile"),
            stock("NESTLEIND", "Nestle India Ltd", "Consumer Goods"),
            stock("NTPC", "NTPC Ltd", "Energy"),
            stock("ONGC", "Oil and Natural Gas Corporation Ltd", "Energy"),
            stock("POWERGRID", "Power Grid Corporation of India Ltd", "Energy"),
            stock("RELIANCE", "Reliance Industries Ltd", "Energy"),
            stock("SBIN", "State Bank of India", "Banking"),
            stock("SUNPHARMA", "Sun Pharmaceutical Industries Ltd", "Pharmaceuticals"),
            stock("TATASTEEL", "Tata Steel Ltd", "Metals"),
            stock("TCS", "Tata Consultancy Services Ltd", "Information Technology"),
            stock("TECHM", "Tech Mahindra Ltd", "Information Technology"),
            stock("TITAN", "Titan Company Ltd", "Consumer Goods"),
            stock("ULTRACEMCO", "UltraTech Cement Ltd", "Infrastructure"),
            stock("WIPRO", "Wipro Ltd", "Information Technology"));

    private final MockPriceGenerator generator = new MockPriceGenerator();
    private final TradingCalendarService calendar;

    public MockMarketDataProvider(TradingCalendarService calendar) {
        this.calendar = calendar;
    }

    @Override
    public String id() {
        return StockPulseProperties.MOCK_PROVIDER;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(true, false, false);
    }

    @Override
    public List<InstrumentInfo> listInstruments(Exchange exchange) {
        return exchange == Exchange.NSE ? NSE_INSTRUMENTS : List.of();
    }

    /** Like a real source, it has candles only for days the market traded and that are over. */
    @Override
    public List<Candle> dailyCandles(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        if (listInstruments(exchange).stream().noneMatch(instrument -> instrument.symbol().equals(symbol))) {
            throw new MarketDataException("Unknown symbol " + exchange + ":" + symbol, false);
        }
        LocalDate lastCompleted = calendar.lastCompletedTradingDay(exchange);
        LocalDate effectiveTo = to.isAfter(lastCompleted) ? lastCompleted : to;
        if (from.isAfter(effectiveTo)) {
            return List.of();
        }
        Set<LocalDate> tradingDays = calendar.tradingDays(exchange, from, effectiveTo);
        return generator.generate(symbol, from, effectiveTo).stream()
                .filter(candle -> tradingDays.contains(candle.date()))
                .toList();
    }

    private static InstrumentInfo stock(String symbol, String name, String sector) {
        return new InstrumentInfo(symbol, name, null, sector, EQUITY_SERIES);
    }
}
