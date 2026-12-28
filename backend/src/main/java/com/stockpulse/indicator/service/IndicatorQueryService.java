package com.stockpulse.indicator.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.DateRange;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.dto.IndicatorParametersResponse;
import com.stockpulse.indicator.dto.IndicatorPointResponse;
import com.stockpulse.indicator.dto.IndicatorSeriesResponse;
import com.stockpulse.indicator.dto.LatestIndicatorsResponse;
import com.stockpulse.indicator.entity.TechnicalIndicator;
import com.stockpulse.indicator.repository.TechnicalIndicatorRepository;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class IndicatorQueryService {

    private final StockService stockService;
    private final StockPriceRepository priceRepository;
    private final TechnicalIndicatorRepository indicatorRepository;

    public IndicatorQueryService(StockService stockService, StockPriceRepository priceRepository,
                                 TechnicalIndicatorRepository indicatorRepository) {
        this.stockService = stockService;
        this.priceRepository = priceRepository;
        this.indicatorRepository = indicatorRepository;
    }

    /** Stored indicators of a stock for a date range; the same range rules as the price history. */
    public IndicatorSeriesResponse getSeries(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        DateRange range = stockService.resolveHistoryRange(from, to);
        Stock stock = stockService.getStock(exchange, symbol);
        List<IndicatorPointResponse> points = indicatorRepository
                .findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
                        stock.getId(), Timeframe.DAILY, range.from(), range.to())
                .stream().map(IndicatorPointResponse::from).toList();
        return new IndicatorSeriesResponse(stock.getExchange().name(), stock.getSymbol(), Timeframe.DAILY.name(),
                range.from(), range.to(), isSample(stock), IndicatorParametersResponse.standard(), points);
    }

    /** The indicators of the stock's most recent trading day, with that day's close and volume for context. */
    public LatestIndicatorsResponse getLatest(Exchange exchange, String symbol) {
        Stock stock = stockService.getStock(exchange, symbol);
        Optional<TechnicalIndicator> latest =
                indicatorRepository.findFirstByStockIdAndTimeframeOrderByTradeDateDesc(stock.getId(), Timeframe.DAILY);
        Optional<StockPrice> price = latest.flatMap(row -> priceRepository
                .findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
                        stock.getId(), Timeframe.DAILY, row.getTradeDate(), row.getTradeDate())
                .stream().findFirst());
        return new LatestIndicatorsResponse(stock.getExchange().name(), stock.getSymbol(), Timeframe.DAILY.name(),
                isSample(stock), IndicatorParametersResponse.standard(),
                price.map(StockPrice::getClose).orElse(null),
                price.map(StockPrice::getVolume).orElse(null),
                latest.map(IndicatorPointResponse::from).orElse(null));
    }

    private boolean isSample(Stock stock) {
        return priceRepository.existsByStockIdAndTimeframeAndDataSource(
                stock.getId(), Timeframe.DAILY, StockPulseProperties.MOCK_PROVIDER);
    }
}
