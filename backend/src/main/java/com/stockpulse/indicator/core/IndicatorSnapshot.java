package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The standard indicators of a stock on one trading day. A value is null while
 * the stock's history is too short for it: a 200-day average needs 200 days.
 */
public record IndicatorSnapshot(
        LocalDate date,
        BigDecimal sma20,
        BigDecimal sma50,
        BigDecimal sma200,
        BigDecimal ema20,
        BigDecimal ema50,
        BigDecimal rsi14,
        BigDecimal macd,
        BigDecimal macdSignal,
        BigDecimal macdHistogram,
        BigDecimal bollingerUpper,
        BigDecimal bollingerMiddle,
        BigDecimal bollingerLower,
        BigDecimal atr14,
        BigDecimal stochasticK,
        BigDecimal stochasticD,
        BigDecimal averageVolume20) {
}
