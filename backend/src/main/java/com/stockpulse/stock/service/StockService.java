package com.stockpulse.stock.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.DateRange;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.stock.core.QuoteCalculator;
import com.stockpulse.stock.dto.PriceHistoryResponse;
import com.stockpulse.stock.dto.QuoteResponse;
import com.stockpulse.stock.dto.StockDetailResponse;
import com.stockpulse.stock.dto.StockSummaryResponse;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockPriceRepository.PriceRange;
import com.stockpulse.stock.repository.StockRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StockService {

    /** A longer range is refused: it would be a very large response for a chart nobody can read. */
    static final int MAX_HISTORY_YEARS = 10;
    private static final int DEFAULT_HISTORY_YEARS = 1;

    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final Clock clock;
    private final StockPulseProperties properties;

    public StockService(StockRepository stockRepository, StockPriceRepository priceRepository, Clock clock,
                        StockPulseProperties properties) {
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.clock = clock;
        this.properties = properties;
    }

    /** Active stocks by symbol, each with its latest quote. {@code query} matches symbol and name. */
    public Page<StockSummaryResponse> search(Exchange exchange, String query, String sector, int page, int size) {
        Page<Stock> stocks = stockRepository.search(exchange, containsPattern(query),
                sector == null ? "" : sector.strip(), PageRequest.of(page, size, Sort.by("symbol")));
        Map<Long, List<StockPrice>> latest = latestTwoByStock(stocks.getContent());
        return stocks.map(stock -> new StockSummaryResponse(stock.getId(), stock.getExchange().name(),
                stock.getSymbol(), stock.getName(), stock.getSector(), quote(latest.get(stock.getId()))));
    }

    public List<String> sectors(Exchange exchange) {
        return stockRepository.findSectors(exchange);
    }

    public StockDetailResponse getDetail(Exchange exchange, String symbol) {
        Stock stock = find(exchange, symbol);
        QuoteResponse quote = quote(latestTwoByStock(List.of(stock)).get(stock.getId()));
        PriceRange yearRange = new PriceRange(null, null);
        LocalDate historyFrom = null;
        if (quote != null) {
            LocalDate latest = quote.tradeDate();
            yearRange = priceRepository.findPriceRange(stock.getId(), Timeframe.DAILY, latest.minusWeeks(52), latest);
            historyFrom = priceRepository.findFirstTradeDate(stock.getId(), Timeframe.DAILY).orElse(null);
        }
        return new StockDetailResponse(stock.getId(), stock.getExchange().name(), stock.getSymbol(), stock.getName(),
                stock.getIsin(), stock.getSector(), stock.getSeries(), stock.isActive(), quote,
                yearRange.high(), yearRange.low(), historyFrom);
    }

    /**
     * Daily candles of a stock. Without dates, the year ending today (exchange time) is returned.
     */
    public PriceHistoryResponse getPriceHistory(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        DateRange range = resolveHistoryRange(from, to);
        LocalDate effectiveFrom = range.from();
        LocalDate effectiveTo = range.to();
        Stock stock = find(exchange, symbol);
        List<StockPrice> prices = priceRepository.findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
                stock.getId(), Timeframe.DAILY, effectiveFrom, effectiveTo);
        return new PriceHistoryResponse(stock.getExchange().name(), stock.getSymbol(), Timeframe.DAILY.name(),
                effectiveFrom, effectiveTo,
                prices.stream().anyMatch(price -> isSample(price.getDataSource())),
                prices.stream().map(StockPrice::toCandle).toList());
    }

    /**
     * The range of a history request. Without dates, the year ending today (exchange time).
     *
     * @throws BusinessException VALIDATION_FAILED when the range is inverted or longer than ten years
     */
    public DateRange resolveHistoryRange(LocalDate from, LocalDate to) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now(clock.withZone(properties.market().zone()));
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusYears(DEFAULT_HISTORY_YEARS);
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "'from' must not be after 'to'.");
        }
        if (effectiveFrom.isBefore(effectiveTo.minusYears(MAX_HISTORY_YEARS))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The date range must not exceed " + MAX_HISTORY_YEARS + " years.");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    /** @throws ResourceNotFoundException when the exchange has no stock with this symbol */
    public Stock getStock(Exchange exchange, String symbol) {
        return find(exchange, symbol);
    }

    /**
     * The latest quote of each given stock, by stock id. A stock without any candle has no entry.
     */
    public Map<Long, QuoteResponse> quotes(Collection<Stock> stocks) {
        Map<Long, QuoteResponse> quotes = new HashMap<>();
        latestTwoByStock(List.copyOf(stocks)).forEach((stockId, prices) -> quotes.put(stockId, quote(prices)));
        return quotes;
    }

    private Stock find(Exchange exchange, String symbol) {
        return stockRepository.findByExchangeAndSymbol(exchange, Stock.normalizeSymbol(symbol))
                .orElseThrow(() -> new ResourceNotFoundException("Stock", exchange + ":" + symbol.strip()));
    }

    private Map<Long, List<StockPrice>> latestTwoByStock(List<Stock> stocks) {
        if (stocks.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = stocks.stream().map(Stock::getId).toList();
        // The query returns each stock's candles newest first, and grouping keeps that order.
        return priceRepository.findLatestTwoDaily(ids).stream().collect(Collectors.groupingBy(StockPrice::getStockId));
    }

    /** @param newestFirst the latest candle and, if there is one, the one before it */
    private QuoteResponse quote(List<StockPrice> newestFirst) {
        if (newestFirst == null || newestFirst.isEmpty()) {
            return null;
        }
        StockPrice latest = newestFirst.get(0);
        var previousClose = newestFirst.size() > 1 ? newestFirst.get(1).getClose() : null;
        return new QuoteResponse(latest.getTradeDate(), latest.getOpen(), latest.getHigh(), latest.getLow(),
                latest.getClose(), previousClose,
                QuoteCalculator.change(latest.getClose(), previousClose),
                QuoteCalculator.changePercent(latest.getClose(), previousClose),
                latest.getVolume(), latest.getDataSource(), isSample(latest.getDataSource()), latest.getFetchedAt());
    }

    private static boolean isSample(String dataSource) {
        return StockPulseProperties.MOCK_PROVIDER.equalsIgnoreCase(dataSource);
    }

    /** Builds a LIKE pattern in which the user's text is matched literally; blank matches everything. */
    private static String containsPattern(String query) {
        if (query == null || query.isBlank()) {
            return "%";
        }
        String escaped = query.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
