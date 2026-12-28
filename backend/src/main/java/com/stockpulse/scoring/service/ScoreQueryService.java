package com.stockpulse.scoring.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.DateRange;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.core.Classification;
import com.stockpulse.scoring.dto.ScoreHistoryResponse;
import com.stockpulse.scoring.dto.ScoreRankingItemResponse;
import com.stockpulse.scoring.dto.ScoreBrief;
import com.stockpulse.scoring.dto.ScoreRankingResponse;
import com.stockpulse.scoring.dto.StockScoreResponse;
import com.stockpulse.scoring.entity.StockScore;
import com.stockpulse.scoring.repository.StockScoreRepository;
import com.stockpulse.scoring.repository.StockScoreRepository.ClassificationCount;
import com.stockpulse.scoring.repository.StockScoreRepository.Ranked;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ScoreQueryService {

    private final StockService stockService;
    private final StockPriceRepository priceRepository;
    private final StockScoreRepository scoreRepository;
    private final ScoringProfileService profileService;
    private final ScoreComponentCodec codec;
    private final StockPulseProperties properties;
    private final Clock clock;

    public ScoreQueryService(StockService stockService, StockPriceRepository priceRepository,
                             StockScoreRepository scoreRepository, ScoringProfileService profileService,
                             ScoreComponentCodec codec, StockPulseProperties properties, Clock clock) {
        this.stockService = stockService;
        this.priceRepository = priceRepository;
        this.scoreRepository = scoreRepository;
        this.profileService = profileService;
        this.codec = codec;
        this.properties = properties;
        this.clock = clock;
    }

    /** A stock's score on each day of a period that has one, by day. */
    public Map<LocalDate, BigDecimal> scoresByDay(Long stockId, LocalDate from, LocalDate to) {
        Map<LocalDate, BigDecimal> scores = new HashMap<>();
        for (StockScore score : scoreRepository
                .findByStockIdAndProfileIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
                        stockId, profileService.current().getId(), Timeframe.DAILY, from, to)) {
            scores.put(score.getTradeDate(), score.getScore());
        }
        return scores;
    }

    /** The most recent score of each given stock, by stock id. A stock that was never scored has no entry. */
    public Map<Long, ScoreBrief> latestOf(Collection<Long> stockIds) {
        if (stockIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ScoreBrief> scores = new HashMap<>();
        for (StockScore score : scoreRepository.findLatestDailyOfStocks(stockIds, profileService.current().getId())) {
            scores.put(score.getStockId(), new ScoreBrief(score.getScore(), score.getClassification(),
                    score.getClassification().label(), score.getTradeDate()));
        }
        return scores;
    }

    /**
     * The scores of all active stocks on the latest scored day up to {@code asOf}, highest first.
     *
     * @param classification restricts the ranking to one classification; null for all
     * @param asOf           today when null
     */
    public RankingResult rank(Exchange exchange, Classification classification, LocalDate asOf, int page, int size) {
        Long profileId = profileService.current().getId();
        Optional<LocalDate> scored = scoreRepository.findLastScoredDate(exchange, profileId, Timeframe.DAILY,
                asOf != null ? asOf : today());
        PageRequest pageRequest = PageRequest.of(page, size);
        Map<Classification, Long> counts = new EnumMap<>(Classification.class);
        for (Classification each : Classification.values()) {
            counts.put(each, 0L);
        }
        if (scored.isEmpty()) {
            return new RankingResult(new ScoreRankingResponse(exchange.name(), Timeframe.DAILY.name(), null, counts,
                    List.of()), Page.empty(pageRequest));
        }
        LocalDate tradeDate = scored.get();
        for (ClassificationCount count : scoreRepository.countByClassification(exchange, profileId, Timeframe.DAILY,
                tradeDate)) {
            counts.put(count.classification(), count.stocks());
        }
        List<Classification> wanted = classification == null
                ? List.of(Classification.values())
                : List.of(classification);
        Page<Ranked> found = scoreRepository.rank(exchange, profileId, Timeframe.DAILY, tradeDate, wanted,
                pageRequest);
        List<ScoreRankingItemResponse> items = found.getContent().stream()
                .map(ranked -> new ScoreRankingItemResponse(ranked.stock().getSymbol(), ranked.stock().getName(),
                        ranked.stock().getSector(), isSample(ranked.stock().getId()), ranked.score().getScore(),
                        ranked.score().getClassification(), ranked.score().getClassification().label(),
                        ranked.score().getCoveragePercent(), codec.fromJson(ranked.score().getComponents())))
                .toList();
        return new RankingResult(new ScoreRankingResponse(exchange.name(), Timeframe.DAILY.name(), tradeDate, counts,
                items), found);
    }

    /** The latest score of a stock up to {@code asOf} (today when null), with what each component found. */
    public StockScoreResponse getLatest(Exchange exchange, String symbol, LocalDate asOf) {
        Stock stock = stockService.getStock(exchange, symbol);
        Optional<StockScore> latest = scoreRepository
                .findFirstByStockIdAndProfileIdAndTimeframeAndTradeDateLessThanEqualOrderByTradeDateDesc(
                        stock.getId(), profileService.current().getId(), Timeframe.DAILY,
                        asOf != null ? asOf : today());
        boolean sample = isSample(stock.getId());
        return latest
                .map(score -> new StockScoreResponse(stock.getExchange().name(), stock.getSymbol(),
                        score.getTradeDate(), score.getScore(), score.getClassification(),
                        score.getClassification().label(), score.getCoveragePercent(), sample,
                        codec.fromJson(score.getComponents())))
                .orElseGet(() -> new StockScoreResponse(stock.getExchange().name(), stock.getSymbol(), null, null,
                        null, null, null, sample, List.of()));
    }

    /** The scores of a stock in a date range, oldest first; the same range rules as the price history. */
    public ScoreHistoryResponse getHistory(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        DateRange range = stockService.resolveHistoryRange(from, to);
        Stock stock = stockService.getStock(exchange, symbol);
        List<ScoreHistoryResponse.Point> points = scoreRepository
                .findByStockIdAndProfileIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(stock.getId(),
                        profileService.current().getId(), Timeframe.DAILY, range.from(), range.to())
                .stream()
                .map(score -> new ScoreHistoryResponse.Point(score.getTradeDate(), score.getScore(),
                        score.getClassification()))
                .toList();
        return new ScoreHistoryResponse(stock.getExchange().name(), stock.getSymbol(), range.from(), range.to(),
                isSample(stock.getId()), points);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(properties.market().zone()));
    }

    private boolean isSample(Long stockId) {
        return priceRepository.existsByStockIdAndTimeframeAndDataSource(
                stockId, Timeframe.DAILY, StockPulseProperties.MOCK_PROVIDER);
    }

    /**
     * A page of the ranking.
     *
     * @param paging the page the response was built from, for its paging details only
     */
    public record RankingResult(ScoreRankingResponse response, Page<?> paging) {
    }
}
