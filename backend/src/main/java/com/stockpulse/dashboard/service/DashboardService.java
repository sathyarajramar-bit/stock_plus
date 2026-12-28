package com.stockpulse.dashboard.service;

import com.stockpulse.analysis.dto.AnalysisRunResponse;
import com.stockpulse.analysis.dto.ResearchWatchlistResponse;
import com.stockpulse.analysis.dto.StrategyResponse;
import com.stockpulse.analysis.dto.WatchlistEntryResponse;
import com.stockpulse.analysis.service.AnalysisQueryService;
import com.stockpulse.analysis.service.DailyAnalysisService;
import com.stockpulse.analysis.service.StrategyService;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.dashboard.core.MarketOverview;
import com.stockpulse.dashboard.core.MarketOverview.StockDay;
import com.stockpulse.dashboard.dto.DashboardResponse;
import com.stockpulse.dashboard.dto.DashboardResponse.DataStatus;
import com.stockpulse.dashboard.dto.DashboardResponse.Patterns;
import com.stockpulse.dashboard.dto.DashboardResponse.RunStatus;
import com.stockpulse.dashboard.dto.DashboardResponse.Scores;
import com.stockpulse.dashboard.dto.DashboardResponse.TopScore;
import com.stockpulse.dashboard.dto.DashboardResponse.WatchlistSummary;
import com.stockpulse.marketdata.dto.SyncRunResponse;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.pattern.core.PatternDirection;
import com.stockpulse.pattern.entity.DetectedPattern;
import com.stockpulse.pattern.repository.DetectedPatternRepository;
import com.stockpulse.scoring.dto.ScoreRankingResponse;
import com.stockpulse.scoring.service.ScoreQueryService;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Puts together the dashboard from what the other modules have stored. It calculates nothing new but the overview. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    /** The cache of dashboards by exchange: the same for every user, and costly to put together. */
    public static final String CACHE = "dashboard";

    static final int MOVERS = 5;
    static final int TOP_SCORES = 5;
    static final int WATCHLIST_SYMBOLS = 5;

    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final DetectedPatternRepository patternRepository;
    private final ScoreQueryService scoreQueryService;
    private final StrategyService strategyService;
    private final AnalysisQueryService analysisQueryService;
    private final MarketDataSyncService syncService;
    private final DailyAnalysisService analysisService;
    private final StockPulseProperties properties;
    private final Clock clock;

    public DashboardService(StockRepository stockRepository, StockPriceRepository priceRepository,
                            DetectedPatternRepository patternRepository, ScoreQueryService scoreQueryService,
                            StrategyService strategyService, AnalysisQueryService analysisQueryService,
                            MarketDataSyncService syncService, DailyAnalysisService analysisService,
                            StockPulseProperties properties, Clock clock) {
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.patternRepository = patternRepository;
        this.scoreQueryService = scoreQueryService;
        this.strategyService = strategyService;
        this.analysisQueryService = analysisQueryService;
        this.syncService = syncService;
        this.analysisService = analysisService;
        this.properties = properties;
        this.clock = clock;
    }

    @Cacheable(CACHE)
    public DashboardResponse get(Exchange exchange) {
        List<Stock> stocks = stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange);
        List<Long> stockIds = stocks.stream().map(Stock::getId).toList();
        LocalDate today = LocalDate.now(clock.withZone(properties.market().zone()));
        Optional<LocalDate> latest = stockIds.isEmpty()
                ? Optional.empty()
                : priceRepository.findLastTradeDateUpTo(stockIds, Timeframe.DAILY, today);
        DataStatus status = dataStatus();
        if (latest.isEmpty()) {
            return new DashboardResponse(exchange.name(), null, false, 0, new MarketOverview.Breadth(0, 0, 0, 0),
                    List.of(), List.of(), List.of(), List.of(), scores(exchange), new Patterns(0, 0, 0),
                    watchlists(), status);
        }
        LocalDate tradeDate = latest.get();

        // The two latest candles of each stock: the day itself and the close before it.
        Map<Long, List<StockPrice>> pricesByStock = new HashMap<>();
        for (StockPrice price : priceRepository.findLatestTwoDaily(stockIds)) {
            pricesByStock.computeIfAbsent(price.getStockId(), id -> new ArrayList<>()).add(price);
        }
        List<StockDay> days = new ArrayList<>();
        boolean sampleData = false;
        for (Stock stock : stocks) {
            List<StockPrice> prices = pricesByStock.get(stock.getId());
            // A stock whose latest candle is older (its sync failed, or it stopped trading) is left out.
            if (prices == null || !prices.get(0).getTradeDate().equals(tradeDate)) {
                continue;
            }
            StockPrice current = prices.get(0);
            sampleData |= StockPulseProperties.MOCK_PROVIDER.equalsIgnoreCase(current.getDataSource());
            days.add(new StockDay(stock.getSymbol(), stock.getName(), stock.getSector(), current.getClose(),
                    prices.size() > 1 ? prices.get(1).getClose() : null, current.getVolume()));
        }
        MarketOverview overview = MarketOverview.of(days, MOVERS);
        return new DashboardResponse(exchange.name(), tradeDate, sampleData, days.size(), overview.breadth(),
                overview.gainers(), overview.losers(), overview.mostActive(), overview.sectors(), scores(exchange),
                patterns(stockIds, tradeDate), watchlists(), status);
    }

    private Scores scores(Exchange exchange) {
        ScoreRankingResponse ranking = scoreQueryService.rank(exchange, null, null, 0, TOP_SCORES).response();
        List<TopScore> top = ranking.scores().stream()
                .map(item -> new TopScore(item.symbol(), item.stockName(), item.score(), item.classification(),
                        item.classificationLabel()))
                .toList();
        return new Scores(ranking.tradeDate(), ranking.stocksByClassification(), top);
    }

    private Patterns patterns(List<Long> stockIds, LocalDate tradeDate) {
        int bullish = 0;
        int bearish = 0;
        int neutral = 0;
        for (DetectedPattern pattern : patternRepository.findByStockIdInAndTimeframeAndDetectedDateBetween(stockIds,
                Timeframe.DAILY, tradeDate, tradeDate)) {
            PatternDirection direction = pattern.getPattern().direction();
            if (direction == PatternDirection.BULLISH) {
                bullish++;
            } else if (direction == PatternDirection.BEARISH) {
                bearish++;
            } else {
                neutral++;
            }
        }
        return new Patterns(bullish, bearish, neutral);
    }

    private List<WatchlistSummary> watchlists() {
        List<WatchlistSummary> summaries = new ArrayList<>();
        for (StrategyResponse strategy : strategyService.listActive()) {
            ResearchWatchlistResponse watchlist = analysisQueryService.watchlist(strategy.id(), null);
            summaries.add(new WatchlistSummary(strategy.id(), strategy.name(), watchlist.tradeDate(),
                    watchlist.entries().size(),
                    watchlist.entries().stream().limit(WATCHLIST_SYMBOLS).map(WatchlistEntryResponse::symbol)
                            .toList()));
        }
        return summaries;
    }

    private DataStatus dataStatus() {
        RunStatus lastSync = syncService.listRuns(0, 1).stream().findFirst()
                .map(DashboardService::toStatus).orElse(null);
        RunStatus lastAnalysis = analysisService.listRuns(0, 1).stream().findFirst()
                .map(run -> new RunStatus(run.status().name(), run.startedAt(), run.finishedAt())).orElse(null);
        return new DataStatus(lastSync, lastAnalysis);
    }

    private static RunStatus toStatus(SyncRunResponse run) {
        return new RunStatus(run.status(), run.startedAt(), run.finishedAt());
    }
}
