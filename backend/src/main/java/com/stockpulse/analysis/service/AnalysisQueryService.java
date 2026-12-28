package com.stockpulse.analysis.service;

import com.stockpulse.analysis.dto.AnalysisDayResponse;
import com.stockpulse.analysis.dto.ResearchWatchlistResponse;
import com.stockpulse.analysis.dto.StockAnalysisResponse;
import com.stockpulse.analysis.dto.StrategyResponse;
import com.stockpulse.analysis.dto.WatchlistEntryResponse;
import com.stockpulse.analysis.entity.StockAnalysis;
import com.stockpulse.analysis.entity.TradingStrategy;
import com.stockpulse.analysis.repository.StockAnalysisRepository;
import com.stockpulse.analysis.repository.StockAnalysisRepository.DaySummary;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(readOnly = true)
public class AnalysisQueryService {

    private static final TypeReference<List<String>> SENTENCES = new TypeReference<>() {
    };

    private final StrategyService strategyService;
    private final StockAnalysisRepository analysisRepository;
    private final StockService stockService;
    private final StockPriceRepository priceRepository;
    private final JsonMapper jsonMapper;
    private final StockPulseProperties properties;
    private final Clock clock;

    public AnalysisQueryService(StrategyService strategyService, StockAnalysisRepository analysisRepository,
                                StockService stockService, StockPriceRepository priceRepository,
                                JsonMapper jsonMapper, StockPulseProperties properties, Clock clock) {
        this.strategyService = strategyService;
        this.analysisRepository = analysisRepository;
        this.stockService = stockService;
        this.priceRepository = priceRepository;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * The research watchlist of a strategy on the latest analysed day up to {@code asOf}.
     *
     * @param asOf today when null
     */
    public ResearchWatchlistResponse watchlist(Long strategyId, LocalDate asOf) {
        TradingStrategy strategy = strategyService.get(strategyId);
        StrategyResponse described = strategyService.toResponse(strategy);
        LocalDate upTo = asOf != null ? asOf : LocalDate.now(clock.withZone(properties.market().zone()));
        Optional<LocalDate> analysed = analysisRepository.findLastAnalysedDate(strategyId, Timeframe.DAILY, upTo);
        if (analysed.isEmpty()) {
            return new ResearchWatchlistResponse(described, null, 0, 0, false, List.of());
        }
        LocalDate tradeDate = analysed.get();
        List<WatchlistEntryResponse> entries = analysisRepository
                .findWatchlist(strategyId, Timeframe.DAILY, tradeDate).stream()
                .map(row -> toEntry(row.analysis(), row.stock()))
                .toList();
        DaySummary summary = analysisRepository.summarize(strategyId, Timeframe.DAILY, tradeDate)
                .orElse(new DaySummary(tradeDate, 0, 0, 0));
        return new ResearchWatchlistResponse(described, tradeDate, summary.stocksAnalysed(),
                summary.conditionsMet(), entries.stream().anyMatch(WatchlistEntryResponse::sampleData), entries);
    }

    /** The days a strategy was analysed, newest first, with what each amounted to. */
    public Page<AnalysisDayResponse> days(Long strategyId, int page, int size) {
        strategyService.get(strategyId);
        return analysisRepository.findDays(strategyId, Timeframe.DAILY, PageRequest.of(page, size))
                .map(day -> new AnalysisDayResponse(day.tradeDate(), day.stocksAnalysed(), day.conditionsMet(),
                        day.selected()));
    }

    /** What the analysis stored about a stock, newest day first. */
    public Page<StockAnalysisResponse> ofStock(Exchange exchange, String symbol, int page, int size) {
        Stock stock = stockService.getStock(exchange, symbol);
        return analysisRepository.findOfStock(stock.getId(), Timeframe.DAILY, PageRequest.of(page, size))
                .map(row -> {
                    StockAnalysis analysis = row.analysis();
                    return new StockAnalysisResponse(analysis.getTradeDate(), row.strategy().getId(),
                            row.strategy().getName(), analysis.isSelected(), analysis.getWatchlistRank(),
                            analysis.isConditionsMet(), analysis.isMissingData(), analysis.isScoreMet(),
                            analysis.getScore(), analysis.getClassification(), analysis.getClosePrice(),
                            jsonMapper.readValue(analysis.getReasons(), SENTENCES));
                });
    }

    private WatchlistEntryResponse toEntry(StockAnalysis analysis, Stock stock) {
        boolean sample = priceRepository.existsByStockIdAndTimeframeAndDataSource(stock.getId(), Timeframe.DAILY,
                StockPulseProperties.MOCK_PROVIDER);
        return new WatchlistEntryResponse(analysis.getWatchlistRank(), stock.getSymbol(), stock.getName(),
                stock.getSector(), sample, analysis.getClosePrice(), analysis.getScore(),
                analysis.getClassification(),
                analysis.getClassification() == null ? null : analysis.getClassification().label(),
                jsonMapper.readValue(analysis.getReasons(), SENTENCES));
    }
}
