package com.stockpulse.marketdata.provider;

/**
 * What a provider offers, which depends on the vendor and on the licence held.
 * Features are enabled from these flags, never assumed.
 *
 * @param sampleData true when the data is generated, not real market data; shown to users as such
 * @param intraday   true when candles shorter than a day are available
 * @param liveQuotes true when quotes during the trading session are available (real-time or delayed)
 */
public record ProviderCapabilities(boolean sampleData, boolean intraday, boolean liveQuotes) {
}
