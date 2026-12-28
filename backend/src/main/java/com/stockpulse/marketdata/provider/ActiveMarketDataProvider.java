package com.stockpulse.marketdata.provider;

import com.stockpulse.common.config.StockPulseProperties;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Picks the provider named in the configuration from all that are available.
 * An unknown name stops the application at start-up.
 */
@Component
public class ActiveMarketDataProvider {

    private final MarketDataProvider provider;

    public ActiveMarketDataProvider(List<MarketDataProvider> providers, StockPulseProperties properties) {
        String configured = properties.marketData().provider();
        this.provider = providers.stream()
                .filter(candidate -> candidate.id().equalsIgnoreCase(configured))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown market data provider '" + configured + "'. Available: "
                                + providers.stream().map(MarketDataProvider::id).sorted().toList()));
    }

    public MarketDataProvider get() {
        return provider;
    }
}
