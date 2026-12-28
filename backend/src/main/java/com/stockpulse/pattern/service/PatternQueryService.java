package com.stockpulse.pattern.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.market.DateRange;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.dto.DetectedPatternResponse;
import com.stockpulse.pattern.dto.PatternCatalogueResponse;
import com.stockpulse.pattern.dto.PatternScanItemResponse;
import com.stockpulse.pattern.dto.PatternScanResponse;
import com.stockpulse.pattern.dto.StockPatternsResponse;
import com.stockpulse.pattern.repository.DetectedPatternRepository;
import com.stockpulse.pattern.repository.DetectedPatternRepository.Detection;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PatternQueryService {

    /** Without dates the scan covers the week ending today. */
    static final int DEFAULT_SCAN_DAYS = 7;
    static final int MAX_SCAN_DAYS = 366;

    private final StockService stockService;
    private final StockPriceRepository priceRepository;
    private final DetectedPatternRepository patternRepository;
    private final StockPulseProperties properties;
    private final Clock clock;

    public PatternQueryService(StockService stockService, StockPriceRepository priceRepository,
                               DetectedPatternRepository patternRepository, StockPulseProperties properties,
                               Clock clock) {
        this.stockService = stockService;
        this.priceRepository = priceRepository;
        this.patternRepository = patternRepository;
        this.properties = properties;
        this.clock = clock;
    }

    public PatternCatalogueResponse getCatalogue() {
        return PatternCatalogueResponse.standard();
    }

    /** Patterns of one stock that completed in a date range; the same range rules as the price history. */
    public StockPatternsResponse getForStock(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        DateRange range = stockService.resolveHistoryRange(from, to);
        Stock stock = stockService.getStock(exchange, symbol);
        List<DetectedPatternResponse> patterns = patternRepository
                .findByStockIdAndTimeframeAndDetectedDateBetweenOrderByDetectedDateAscPatternAsc(
                        stock.getId(), Timeframe.DAILY, range.from(), range.to())
                .stream().map(DetectedPatternResponse::from).toList();
        return new StockPatternsResponse(stock.getExchange().name(), stock.getSymbol(), Timeframe.DAILY.name(),
                range.from(), range.to(), isSample(stock.getId()), patterns);
    }

    /**
     * Patterns across all active stocks of an exchange, newest first.
     *
     * @param pattern restricts the scan to one pattern; null for all
     * @throws BusinessException VALIDATION_FAILED when the range is inverted or longer than a year
     */
    public ScanResult scan(Exchange exchange, CandlestickPattern pattern, LocalDate from, LocalDate to, int page,
                           int size) {
        DateRange range = resolveScanRange(from, to);
        List<CandlestickPattern> patterns = pattern == null ? List.of(CandlestickPattern.values()) : List.of(pattern);
        Page<Detection> found = patternRepository.scan(exchange, Timeframe.DAILY, range.from(), range.to(), patterns,
                PageRequest.of(page, size));

        Map<Long, Boolean> sampleByStock = new HashMap<>();
        List<PatternScanItemResponse> items = found.getContent().stream()
                .map(detection -> new PatternScanItemResponse(detection.stock().getSymbol(),
                        detection.stock().getName(), detection.stock().getSector(),
                        sampleByStock.computeIfAbsent(detection.stock().getId(), this::isSample),
                        DetectedPatternResponse.from(detection.pattern())))
                .toList();
        return new ScanResult(new PatternScanResponse(exchange.name(), Timeframe.DAILY.name(), range.from(),
                range.to(), items), found);
    }

    private DateRange resolveScanRange(LocalDate from, LocalDate to) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now(clock.withZone(properties.market().zone()));
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(DEFAULT_SCAN_DAYS - 1L);
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "'from' must not be after 'to'.");
        }
        if (effectiveFrom.isBefore(effectiveTo.minusDays(MAX_SCAN_DAYS))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The date range must not exceed " + MAX_SCAN_DAYS + " days.");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    private boolean isSample(Long stockId) {
        return priceRepository.existsByStockIdAndTimeframeAndDataSource(
                stockId, Timeframe.DAILY, StockPulseProperties.MOCK_PROVIDER);
    }

    /**
     * A page of scan results.
     *
     * @param paging the page the response was built from, for its paging details only
     */
    public record ScanResult(PatternScanResponse response, Page<?> paging) {
    }
}
