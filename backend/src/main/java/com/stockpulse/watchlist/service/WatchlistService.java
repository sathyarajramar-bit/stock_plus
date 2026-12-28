package com.stockpulse.watchlist.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.scoring.dto.ScoreBrief;
import com.stockpulse.scoring.service.ScoreQueryService;
import com.stockpulse.stock.dto.QuoteResponse;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockRepository;
import com.stockpulse.stock.service.StockService;
import com.stockpulse.watchlist.dto.WatchlistRequest;
import com.stockpulse.watchlist.dto.WatchlistResponse;
import com.stockpulse.watchlist.dto.WatchlistStockRequest;
import com.stockpulse.watchlist.dto.WatchlistStockResponse;
import com.stockpulse.watchlist.dto.WatchlistSummaryResponse;
import com.stockpulse.watchlist.entity.Watchlist;
import com.stockpulse.watchlist.entity.WatchlistStock;
import com.stockpulse.watchlist.repository.WatchlistRepository;
import com.stockpulse.watchlist.repository.WatchlistStockRepository;
import com.stockpulse.watchlist.repository.WatchlistStockRepository.StockCount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A user's own watchlists. A user sees and changes only their own. */
@Service
@Transactional
public class WatchlistService {

    static final int MAX_WATCHLISTS_PER_USER = 20;
    static final int MAX_STOCKS_PER_WATCHLIST = 100;

    private static final Logger log = LoggerFactory.getLogger(WatchlistService.class);

    private final WatchlistRepository watchlistRepository;
    private final WatchlistStockRepository entryRepository;
    private final StockRepository stockRepository;
    private final StockService stockService;
    private final ScoreQueryService scoreQueryService;

    public WatchlistService(WatchlistRepository watchlistRepository, WatchlistStockRepository entryRepository,
                            StockRepository stockRepository, StockService stockService,
                            ScoreQueryService scoreQueryService) {
        this.watchlistRepository = watchlistRepository;
        this.entryRepository = entryRepository;
        this.stockRepository = stockRepository;
        this.stockService = stockService;
        this.scoreQueryService = scoreQueryService;
    }

    /**
     * The user's watchlists by name.
     *
     * @param symbol when given, each list also says whether it holds this stock
     */
    @Transactional(readOnly = true)
    public List<WatchlistSummaryResponse> list(Long userId, Exchange exchange, String symbol) {
        Map<Long, Long> counts = new HashMap<>();
        for (StockCount count : entryRepository.countPerWatchlist(userId)) {
            counts.put(count.getWatchlistId(), count.getStocks());
        }
        Set<Long> holding = null;
        if (symbol != null && !symbol.isBlank()) {
            Stock stock = stockService.getStock(exchange, symbol);
            holding = new HashSet<>(entryRepository.findWatchlistIdsHolding(userId, stock.getId()));
        }
        List<WatchlistSummaryResponse> summaries = new ArrayList<>();
        for (Watchlist watchlist : watchlistRepository.findOfUser(userId)) {
            summaries.add(new WatchlistSummaryResponse(watchlist.getId(), watchlist.getName(),
                    watchlist.getDescription(), counts.getOrDefault(watchlist.getId(), 0L),
                    holding == null ? null : holding.contains(watchlist.getId()),
                    watchlist.getCreatedAt(), watchlist.getUpdatedAt()));
        }
        return summaries;
    }

    @Transactional(readOnly = true)
    public WatchlistResponse get(Long userId, Long watchlistId) {
        return toResponse(find(userId, watchlistId));
    }

    public WatchlistResponse create(Long userId, WatchlistRequest request) {
        String name = request.name().strip();
        if (watchlistRepository.countByUserId(userId) >= MAX_WATCHLISTS_PER_USER) {
            throw new BusinessException(ErrorCode.CONFLICT, "You can have at most " + MAX_WATCHLISTS_PER_USER
                    + " watchlists. Delete one you no longer need.");
        }
        requireFreeName(userId, name, null);
        Watchlist watchlist = save(new Watchlist(userId, name, clean(request.description())));
        log.info("User {} created watchlist {}", userId, watchlist.getId());
        return toResponse(watchlist);
    }

    public WatchlistResponse update(Long userId, Long watchlistId, WatchlistRequest request) {
        String name = request.name().strip();
        Watchlist watchlist = find(userId, watchlistId);
        requireFreeName(userId, name, watchlistId);
        watchlist.update(name, clean(request.description()));
        return toResponse(save(watchlist));
    }

    /** Deletes the watchlist with its entries (the database removes them with it). */
    public void delete(Long userId, Long watchlistId) {
        watchlistRepository.delete(find(userId, watchlistId));
        log.info("User {} deleted watchlist {}", userId, watchlistId);
    }

    public WatchlistResponse addStock(Long userId, Long watchlistId, Exchange exchange,
                                      WatchlistStockRequest request) {
        Watchlist watchlist = find(userId, watchlistId);
        Stock stock = stockService.getStock(exchange, request.symbol());
        if (!stock.isActive()) {
            throw new BusinessException(ErrorCode.CONFLICT, stock.getSymbol() + " is no longer tracked.");
        }
        if (entryRepository.findByWatchlistIdAndStockId(watchlistId, stock.getId()).isPresent()) {
            throw alreadyListed(stock, watchlist);
        }
        if (entryRepository.countByWatchlistId(watchlistId) >= MAX_STOCKS_PER_WATCHLIST) {
            throw new BusinessException(ErrorCode.CONFLICT, "A watchlist can hold at most "
                    + MAX_STOCKS_PER_WATCHLIST + " stocks.");
        }
        try {
            entryRepository.saveAndFlush(new WatchlistStock(watchlistId, stock.getId(), clean(request.note())));
        } catch (DataIntegrityViolationException ex) {
            // Two requests at once: the unique constraint let only one of them through.
            throw alreadyListed(stock, watchlist);
        }
        return toResponse(watchlist);
    }

    public WatchlistResponse updateNote(Long userId, Long watchlistId, Exchange exchange, String symbol,
                                        String note) {
        Watchlist watchlist = find(userId, watchlistId);
        findEntry(watchlist, exchange, symbol).setNote(clean(note));
        entryRepository.flush();
        return toResponse(watchlist);
    }

    public WatchlistResponse removeStock(Long userId, Long watchlistId, Exchange exchange, String symbol) {
        Watchlist watchlist = find(userId, watchlistId);
        entryRepository.delete(findEntry(watchlist, exchange, symbol));
        entryRepository.flush();
        return toResponse(watchlist);
    }

    /** Another user's watchlist is reported as not found, so that its existence is not revealed. */
    private Watchlist find(Long userId, Long watchlistId) {
        return watchlistRepository.findByIdAndUserId(watchlistId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Watchlist", watchlistId));
    }

    private WatchlistStock findEntry(Watchlist watchlist, Exchange exchange, String symbol) {
        Stock stock = stockService.getStock(exchange, symbol);
        return entryRepository.findByWatchlistIdAndStockId(watchlist.getId(), stock.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        stock.getSymbol() + " is not on \"" + watchlist.getName() + "\"."));
    }

    private void requireFreeName(Long userId, String name, Long exceptId) {
        if (watchlistRepository.nameTaken(userId, name, exceptId)) {
            throw nameTaken(name);
        }
    }

    /** The unique index is the final word on names: two requests at once cannot both pass the check above. */
    private Watchlist save(Watchlist watchlist) {
        try {
            return watchlistRepository.saveAndFlush(watchlist);
        } catch (DataIntegrityViolationException ex) {
            throw nameTaken(watchlist.getName());
        }
    }

    private static BusinessException nameTaken(String name) {
        return new BusinessException(ErrorCode.CONFLICT, "You already have a watchlist named \"" + name + "\".");
    }

    private static BusinessException alreadyListed(Stock stock, Watchlist watchlist) {
        return new BusinessException(ErrorCode.CONFLICT,
                stock.getSymbol() + " is already on \"" + watchlist.getName() + "\".");
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private WatchlistResponse toResponse(Watchlist watchlist) {
        List<WatchlistStock> entries = entryRepository.findByWatchlistIdOrderByCreatedAtAscIdAsc(watchlist.getId());
        Map<Long, Stock> stocks = new HashMap<>();
        for (Stock stock : stockRepository.findAllById(entries.stream().map(WatchlistStock::getStockId).toList())) {
            stocks.put(stock.getId(), stock);
        }
        Map<Long, QuoteResponse> quotes = stockService.quotes(stocks.values());
        Map<Long, ScoreBrief> scores = scoreQueryService.latestOf(stocks.keySet());

        List<WatchlistStockResponse> rows = new ArrayList<>();
        boolean sampleData = false;
        for (WatchlistStock entry : entries) {
            Stock stock = stocks.get(entry.getStockId());
            QuoteResponse quote = quotes.get(stock.getId());
            sampleData |= quote != null && quote.sampleData();
            rows.add(new WatchlistStockResponse(stock.getSymbol(), stock.getName(), stock.getSector(),
                    entry.getNote(), entry.getCreatedAt(), quote, scores.get(stock.getId())));
        }
        return new WatchlistResponse(watchlist.getId(), watchlist.getName(), watchlist.getDescription(), rows,
                sampleData, watchlist.getCreatedAt(), watchlist.getUpdatedAt());
    }
}
