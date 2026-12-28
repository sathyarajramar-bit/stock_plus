package com.stockpulse.pattern.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;

/** The parts of a candle that pattern rules talk about. */
final class CandleShape {

    private final Candle candle;

    CandleShape(Candle candle) {
        this.candle = candle;
    }

    Candle candle() {
        return candle;
    }

    boolean isRising() {
        return candle.close().compareTo(candle.open()) > 0;
    }

    boolean isFalling() {
        return candle.close().compareTo(candle.open()) < 0;
    }

    /** Distance between open and close. */
    BigDecimal body() {
        return candle.close().subtract(candle.open()).abs();
    }

    /** Distance between high and low. */
    BigDecimal range() {
        return candle.high().subtract(candle.low());
    }

    BigDecimal bodyTop() {
        return candle.open().max(candle.close());
    }

    BigDecimal bodyBottom() {
        return candle.open().min(candle.close());
    }

    BigDecimal upperShadow() {
        return candle.high().subtract(bodyTop());
    }

    BigDecimal lowerShadow() {
        return bodyBottom().subtract(candle.low());
    }

    /** Twice the middle of the body, which avoids a division when comparing against it. */
    BigDecimal twiceBodyMiddle() {
        return candle.open().add(candle.close());
    }

    boolean isDoji() {
        return range().signum() > 0 && body().compareTo(range().multiply(PatternRules.DOJI_MAX_BODY_SHARE)) <= 0;
    }
}
