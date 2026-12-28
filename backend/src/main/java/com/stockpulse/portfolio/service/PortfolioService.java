package com.stockpulse.portfolio.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.portfolio.core.PortfolioValuation;
import com.stockpulse.portfolio.core.PortfolioValuation.Holding;
import com.stockpulse.portfolio.core.PortfolioValuation.Totals;
import com.stockpulse.portfolio.core.PortfolioValuation.Valued;
import com.stockpulse.portfolio.core.PositionLedger;
import com.stockpulse.portfolio.core.PositionLedger.OversoldException;
import com.stockpulse.portfolio.core.PositionLedger.Position;
import com.stockpulse.portfolio.core.PositionLedger.Trade;
import com.stockpulse.portfolio.core.TransactionType;
import com.stockpulse.portfolio.dto.PortfolioRequest;
import com.stockpulse.portfolio.dto.PortfolioResponse;
import com.stockpulse.portfolio.dto.PortfolioResponse.ClosedPositionResponse;
import com.stockpulse.portfolio.dto.PortfolioResponse.HoldingResponse;
import com.stockpulse.portfolio.dto.PortfolioResponse.Summary;
import com.stockpulse.portfolio.dto.PortfolioSummaryResponse;
import com.stockpulse.portfolio.dto.TransactionRequest;
import com.stockpulse.portfolio.dto.TransactionResponse;
import com.stockpulse.portfolio.entity.Portfolio;
import com.stockpulse.portfolio.entity.PortfolioHolding;
import com.stockpulse.portfolio.entity.PortfolioTransaction;
import com.stockpulse.portfolio.repository.PortfolioHoldingRepository;
import com.stockpulse.portfolio.repository.PortfolioRepository;
import com.stockpulse.portfolio.repository.PortfolioTransactionRepository;
import com.stockpulse.stock.dto.QuoteResponse;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockRepository;
import com.stockpulse.stock.service.StockService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A user's portfolios: the trades they recorded and the positions those add up to.
 * A user sees and changes only their own.
 */
@Service
@Transactional
public class PortfolioService {

    static final int MAX_PORTFOLIOS_PER_USER = 10;
    static final int MAX_TRANSACTIONS_PER_PORTFOLIO = 5000;

    private static final Logger log = LoggerFactory.getLogger(PortfolioService.class);

    private final PortfolioRepository portfolioRepository;
    private final PortfolioTransactionRepository transactionRepository;
    private final PortfolioHoldingRepository holdingRepository;
    private final StockRepository stockRepository;
    private final StockService stockService;
    private final StockPulseProperties properties;
    private final Clock clock;

    public PortfolioService(PortfolioRepository portfolioRepository,
                            PortfolioTransactionRepository transactionRepository,
                            PortfolioHoldingRepository holdingRepository, StockRepository stockRepository,
                            StockService stockService, StockPulseProperties properties, Clock clock) {
        this.portfolioRepository = portfolioRepository;
        this.transactionRepository = transactionRepository;
        this.holdingRepository = holdingRepository;
        this.stockRepository = stockRepository;
        this.stockService = stockService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PortfolioSummaryResponse> list(Long userId) {
        List<Portfolio> portfolios = portfolioRepository.findOfUser(userId);
        Map<Long, List<PortfolioHolding>> holdings = new HashMap<>();
        for (PortfolioHolding holding : holdingRepository.findByPortfolioIdIn(
                portfolios.stream().map(Portfolio::getId).toList())) {
            holdings.computeIfAbsent(holding.getPortfolioId(), id -> new ArrayList<>()).add(holding);
        }
        return portfolios.stream().map(portfolio -> {
            List<PortfolioHolding> open = holdings.getOrDefault(portfolio.getId(), List.of()).stream()
                    .filter(holding -> holding.getQuantity() > 0).toList();
            BigDecimal invested = open.stream().map(PortfolioHolding::getInvestedAmount)
                    .reduce(BigDecimal.ZERO.setScale(PositionLedger.MONEY_SCALE), BigDecimal::add);
            return new PortfolioSummaryResponse(portfolio.getId(), portfolio.getName(), portfolio.getDescription(),
                    open.size(), invested, portfolio.getCreatedAt(), portfolio.getUpdatedAt());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PortfolioResponse get(Long userId, Long portfolioId) {
        return toResponse(find(userId, portfolioId));
    }

    public PortfolioResponse create(Long userId, PortfolioRequest request) {
        String name = request.name().strip();
        if (portfolioRepository.countByUserId(userId) >= MAX_PORTFOLIOS_PER_USER) {
            throw new BusinessException(ErrorCode.CONFLICT, "You can have at most " + MAX_PORTFOLIOS_PER_USER
                    + " portfolios. Delete one you no longer need.");
        }
        requireFreeName(userId, name, null);
        Portfolio portfolio = save(new Portfolio(userId, name, clean(request.description())));
        log.info("User {} created portfolio {}", userId, portfolio.getId());
        return toResponse(portfolio);
    }

    public PortfolioResponse update(Long userId, Long portfolioId, PortfolioRequest request) {
        String name = request.name().strip();
        Portfolio portfolio = find(userId, portfolioId);
        requireFreeName(userId, name, portfolioId);
        portfolio.update(name, clean(request.description()));
        return toResponse(save(portfolio));
    }

    /** Deletes the portfolio with its trades and holdings (the database removes them with it). */
    public void delete(Long userId, Long portfolioId) {
        portfolioRepository.delete(find(userId, portfolioId));
        log.info("User {} deleted portfolio {}", userId, portfolioId);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> listTransactions(Long userId, Long portfolioId, int page, int size) {
        Portfolio portfolio = find(userId, portfolioId);
        Page<PortfolioTransaction> transactions =
                transactionRepository.findRecent(portfolio.getId(), PageRequest.of(page, size));
        Map<Long, Stock> stocks = stocksById(transactions.stream().map(PortfolioTransaction::getStockId).toList());
        return transactions.map(transaction -> toResponse(transaction, stocks.get(transaction.getStockId())));
    }

    /**
     * Records a trade and brings the position in that stock up to date.
     *
     * <p>The trade may be dated in the past, between trades already recorded. The whole history
     * of the stock is therefore replayed with it, and the trade is refused if any sale, this one
     * or a later one, would then sell more shares than were held on its day.
     */
    public TransactionResponse addTransaction(Long userId, Long portfolioId, Exchange exchange,
                                              TransactionRequest request) {
        Portfolio portfolio = lock(userId, portfolioId);
        Stock stock = stockService.getStock(exchange, request.symbol());
        LocalDate today = LocalDate.now(clock.withZone(properties.market().zone()));
        if (request.tradeDate().isAfter(today)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "The day of the trade cannot be in the future.");
        }
        if (transactionRepository.countByPortfolioId(portfolioId) >= MAX_TRANSACTIONS_PER_PORTFOLIO) {
            throw new BusinessException(ErrorCode.CONFLICT, "A portfolio can hold at most "
                    + MAX_TRANSACTIONS_PER_PORTFOLIO + " trades.");
        }
        BigDecimal charges = request.charges() == null
                ? BigDecimal.ZERO.setScale(PositionLedger.MONEY_SCALE)
                : request.charges().setScale(PositionLedger.MONEY_SCALE, RoundingMode.HALF_UP);
        PortfolioTransaction transaction = new PortfolioTransaction(portfolioId, stock.getId(), request.type(),
                request.tradeDate(), request.quantity(), request.price(), charges, clean(request.note()));

        // The new trade has no id yet; among the trades of its day it comes last, as it was entered last.
        List<Trade> trades = new ArrayList<>();
        boolean placed = false;
        for (PortfolioTransaction existing
                : transactionRepository.findByPortfolioIdAndStockIdOrderByTradeDateAscIdAsc(portfolioId, stock.getId())) {
            if (!placed && existing.getTradeDate().isAfter(transaction.getTradeDate())) {
                trades.add(transaction.toTrade());
                placed = true;
            }
            trades.add(existing.toTrade());
        }
        if (!placed) {
            trades.add(transaction.toTrade());
        }
        Position position;
        try {
            position = PositionLedger.replay(trades);
        } catch (OversoldException e) {
            throw new BusinessException(ErrorCode.CONFLICT, oversoldMessage(stock, e, transaction.toTrade()));
        }
        transaction = transactionRepository.save(transaction);
        store(portfolio, stock, position);
        log.info("User {} recorded a {} of {} {} in portfolio {}", userId, request.type(), request.quantity(),
                stock.getSymbol(), portfolioId);
        return toResponse(transaction, stock);
    }

    /**
     * Removes a trade and brings the position up to date. A purchase cannot be removed while a
     * later sale depends on its shares.
     */
    public void deleteTransaction(Long userId, Long portfolioId, Long transactionId) {
        Portfolio portfolio = lock(userId, portfolioId);
        PortfolioTransaction transaction = transactionRepository.findByIdAndPortfolioId(transactionId, portfolioId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction", transactionId));
        Stock stock = stockRepository.findById(transaction.getStockId())
                .orElseThrow(() -> new ResourceNotFoundException("Stock", transaction.getStockId()));
        List<Trade> remaining = transactionRepository
                .findByPortfolioIdAndStockIdOrderByTradeDateAscIdAsc(portfolioId, stock.getId()).stream()
                .filter(each -> !each.getId().equals(transactionId))
                .map(PortfolioTransaction::toTrade)
                .toList();
        Position position;
        try {
            position = PositionLedger.replay(remaining);
        } catch (OversoldException e) {
            throw new BusinessException(ErrorCode.CONFLICT, "This purchase cannot be removed: without it, the sale "
                    + "of " + e.sale().quantity() + " " + stock.getSymbol() + " on " + e.sale().tradeDate()
                    + " would exceed the " + e.held() + " held. Remove that sale first.");
        }
        transactionRepository.delete(transaction);
        if (remaining.isEmpty()) {
            holdingRepository.findByPortfolioIdAndStockId(portfolioId, stock.getId())
                    .ifPresent(holdingRepository::delete);
        } else {
            store(portfolio, stock, position);
        }
        log.info("User {} removed transaction {} from portfolio {}", userId, transactionId, portfolioId);
    }

    private void store(Portfolio portfolio, Stock stock, Position position) {
        PortfolioHolding holding = holdingRepository.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId())
                .orElse(null);
        if (holding == null) {
            holdingRepository.save(new PortfolioHolding(portfolio.getId(), stock.getId(), position));
        } else {
            holding.apply(position);
        }
    }

    private static String oversoldMessage(Stock stock, OversoldException e, Trade added) {
        Trade sale = e.sale();
        if (sale.equals(added) && added.type() == TransactionType.SELL) {
            return "You cannot sell " + sale.quantity() + " " + stock.getSymbol() + " on " + sale.tradeDate()
                    + ": " + (e.held() == 0 ? "none were" : "only " + e.held() + " were") + " held on that day.";
        }
        return "With this trade, the sale of " + sale.quantity() + " " + stock.getSymbol() + " on "
                + sale.tradeDate() + " would exceed the " + e.held() + " held on that day.";
    }

    /** Another user's portfolio is reported as not found, so that its existence is not revealed. */
    private Portfolio find(Long userId, Long portfolioId) {
        return portfolioRepository.findByIdAndUserId(portfolioId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio", portfolioId));
    }

    private Portfolio lock(Long userId, Long portfolioId) {
        return portfolioRepository.findForUpdate(portfolioId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio", portfolioId));
    }

    private void requireFreeName(Long userId, String name, Long exceptId) {
        if (portfolioRepository.nameTaken(userId, name, exceptId)) {
            throw nameTaken(name);
        }
    }

    /** The unique index is the final word on names: two requests at once cannot both pass the check above. */
    private Portfolio save(Portfolio portfolio) {
        try {
            return portfolioRepository.saveAndFlush(portfolio);
        } catch (DataIntegrityViolationException ex) {
            throw nameTaken(portfolio.getName());
        }
    }

    private static BusinessException nameTaken(String name) {
        return new BusinessException(ErrorCode.CONFLICT, "You already have a portfolio named \"" + name + "\".");
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private Map<Long, Stock> stocksById(Collection<Long> stockIds) {
        Map<Long, Stock> stocks = new HashMap<>();
        for (Stock stock : stockRepository.findAllById(stockIds)) {
            stocks.put(stock.getId(), stock);
        }
        return stocks;
    }

    private static TransactionResponse toResponse(PortfolioTransaction transaction, Stock stock) {
        BigDecimal amount = transaction.getPrice().multiply(BigDecimal.valueOf(transaction.getQuantity()))
                .setScale(PositionLedger.MONEY_SCALE, RoundingMode.HALF_UP);
        return new TransactionResponse(transaction.getId(), stock.getSymbol(), stock.getName(),
                transaction.getType(), transaction.getTradeDate(), transaction.getQuantity(), transaction.getPrice(),
                amount, transaction.getCharges(), transaction.getNote(), transaction.getCreatedAt());
    }

    private PortfolioResponse toResponse(Portfolio portfolio) {
        List<PortfolioHolding> all = holdingRepository.findByPortfolioId(portfolio.getId());
        Map<Long, Stock> stocks = stocksById(all.stream().map(PortfolioHolding::getStockId).toList());
        List<PortfolioHolding> open = all.stream().filter(holding -> holding.getQuantity() > 0).toList();
        Map<Long, QuoteResponse> quotes = stockService.quotes(
                open.stream().map(holding -> stocks.get(holding.getStockId())).toList());

        List<Holding> toValue = open.stream().map(holding -> {
            QuoteResponse quote = quotes.get(holding.getStockId());
            return new Holding(holding.getStockId(), holding.getQuantity(), holding.getInvestedAmount(),
                    quote == null ? null : quote.close(), quote == null ? null : quote.previousClose());
        }).toList();
        PortfolioValuation.Result valuation = PortfolioValuation.value(toValue);
        Map<Long, Valued> valued = new HashMap<>();
        valuation.holdings().forEach(each -> valued.put(each.key(), each));

        List<HoldingResponse> holdings = new ArrayList<>();
        LocalDate priceDate = null;
        boolean sampleData = false;
        for (PortfolioHolding holding : open) {
            Stock stock = stocks.get(holding.getStockId());
            QuoteResponse quote = quotes.get(holding.getStockId());
            Valued value = valued.get(holding.getStockId());
            if (quote != null) {
                sampleData |= quote.sampleData();
                if (priceDate == null || quote.tradeDate().isAfter(priceDate)) {
                    priceDate = quote.tradeDate();
                }
            }
            holdings.add(new HoldingResponse(stock.getSymbol(), stock.getName(), stock.getSector(),
                    holding.getQuantity(), holding.getAverageCost(), holding.getInvestedAmount(),
                    quote == null ? null : quote.close(), quote == null ? null : quote.tradeDate(),
                    value.marketValue(), value.unrealizedPnl(), value.unrealizedPnlPercent(), value.dayChange(),
                    value.allocationPercent(), holding.getRealizedPnl()));
        }
        // Largest value first; holdings that could not be valued last, by symbol.
        holdings.sort(Comparator.comparing(HoldingResponse::marketValue,
                        Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                .thenComparing(HoldingResponse::symbol));

        List<ClosedPositionResponse> closed = all.stream()
                .filter(holding -> holding.getQuantity() == 0)
                .map(holding -> {
                    Stock stock = stocks.get(holding.getStockId());
                    return new ClosedPositionResponse(stock.getSymbol(), stock.getName(), holding.getRealizedPnl(),
                            holding.getChargesPaid());
                })
                .sorted(Comparator.comparing(ClosedPositionResponse::symbol))
                .toList();

        BigDecimal zero = BigDecimal.ZERO.setScale(PositionLedger.MONEY_SCALE);
        BigDecimal realized = all.stream().map(PortfolioHolding::getRealizedPnl).reduce(zero, BigDecimal::add);
        BigDecimal charges = all.stream().map(PortfolioHolding::getChargesPaid).reduce(zero, BigDecimal::add);
        Totals totals = valuation.totals();
        Summary summary = new Summary(totals.investedAmount(), totals.marketValue(), totals.unrealizedPnl(),
                totals.unrealizedPnlPercent(), totals.dayChange(), realized, charges, totals.holdingsWithoutPrice());
        return new PortfolioResponse(portfolio.getId(), portfolio.getName(), portfolio.getDescription(), summary,
                holdings, closed, transactionRepository.countByPortfolioId(portfolio.getId()), priceDate, sampleData,
                portfolio.getCreatedAt(), portfolio.getUpdatedAt());
    }
}
