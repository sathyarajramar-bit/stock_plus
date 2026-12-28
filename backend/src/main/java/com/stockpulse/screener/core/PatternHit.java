package com.stockpulse.screener.core;

import com.stockpulse.pattern.core.CandlestickPattern;
import java.time.LocalDate;

/** A candlestick pattern of the stock and the day it completed. */
public record PatternHit(CandlestickPattern pattern, LocalDate date) {
}
