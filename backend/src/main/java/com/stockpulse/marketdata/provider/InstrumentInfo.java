package com.stockpulse.marketdata.provider;

/**
 * A listed stock as described by a provider.
 *
 * @param isin   may be null when the provider does not supply it
 * @param sector may be null when the provider does not classify stocks
 * @param series exchange series, e.g. "EQ" for ordinary equity on the NSE
 */
public record InstrumentInfo(String symbol, String name, String isin, String sector, String series) {
}
