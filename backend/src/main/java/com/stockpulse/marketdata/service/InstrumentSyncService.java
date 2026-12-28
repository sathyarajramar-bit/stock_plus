package com.stockpulse.marketdata.service;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.provider.InstrumentInfo;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the list of stocks in step with what the provider lists. */
@Service
public class InstrumentSyncService {

    private static final Logger log = LoggerFactory.getLogger(InstrumentSyncService.class);

    private final StockRepository stockRepository;

    public InstrumentSyncService(StockRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    /**
     * Adds new stocks, updates changed ones and deactivates those the provider no
     * longer lists. A stock is never deleted: its price history stays available.
     *
     * @return the stocks that are active after the sync, by symbol
     */
    @Transactional
    public List<Stock> sync(MarketDataProvider provider, Exchange exchange) {
        List<InstrumentInfo> instruments = provider.listInstruments(exchange);
        if (instruments.isEmpty()) {
            // An empty list is far more likely a provider problem than every stock being delisted.
            log.warn("Provider {} returned no instruments for {}; stock list left unchanged", provider.id(), exchange);
            return stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange);
        }
        Map<String, Stock> existing = stockRepository.findByExchange(exchange).stream()
                .collect(Collectors.toMap(Stock::getSymbol, Function.identity()));
        Set<String> listed = new HashSet<>();
        int added = 0;
        int updated = 0;

        for (InstrumentInfo instrument : instruments) {
            String symbol = Stock.normalizeSymbol(instrument.symbol());
            listed.add(symbol);
            Stock stock = existing.get(symbol);
            if (stock == null) {
                stockRepository.save(new Stock(exchange, symbol, instrument.name(), instrument.isin(),
                        instrument.sector(), instrument.series()));
                added++;
            } else if (stock.updateListing(instrument.name(), instrument.isin(), instrument.sector(),
                    instrument.series())) {
                updated++;
            }
        }
        int deactivated = 0;
        for (Stock stock : existing.values()) {
            if (stock.isActive() && !listed.contains(stock.getSymbol())) {
                stock.deactivate();
                deactivated++;
            }
        }
        stockRepository.flush();
        log.info("Instrument sync for {}: {} added, {} updated, {} deactivated", exchange, added, updated, deactivated);
        return stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange);
    }
}
