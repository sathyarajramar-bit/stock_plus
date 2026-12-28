package com.stockpulse.common.market;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One day of trading in a stock: the shared input of the market data sync and
 * of every calculation (indicators, patterns, backtests).
 */
public record Candle(LocalDate date, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, long volume) {
}
