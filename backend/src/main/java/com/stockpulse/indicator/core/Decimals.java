package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Arithmetic rules shared by all indicators.
 *
 * <p>Calculations run at 16 significant digits and are rounded to four decimals
 * only when a result leaves a calculator. Indicators that feed on their own
 * previous value (EMA, RSI, ATR) keep the unrounded value between days, so
 * rounding never accumulates over a long history.
 */
final class Decimals {

    static final MathContext PRECISION = MathContext.DECIMAL64;
    static final int RESULT_SCALE = 4;
    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    static final BigDecimal FIFTY = BigDecimal.valueOf(50);

    private Decimals() {
    }

    static BigDecimal round(BigDecimal value) {
        return value == null ? null : value.setScale(RESULT_SCALE, RoundingMode.HALF_UP);
    }

    static List<BigDecimal> round(List<BigDecimal> values) {
        List<BigDecimal> rounded = new ArrayList<>(values.size());
        for (BigDecimal value : values) {
            rounded.add(round(value));
        }
        return Collections.unmodifiableList(rounded);
    }

    /** A list of the given size in which no day has a value yet. */
    static List<BigDecimal> empty(int size) {
        return new ArrayList<>(Collections.nCopies(size, null));
    }

    static void requirePeriod(int period, String name) {
        if (period < 1) {
            throw new IllegalArgumentException(name + " must be at least 1, but is " + period);
        }
    }

    static void requireValues(List<BigDecimal> values) {
        if (values == null) {
            throw new IllegalArgumentException("Input values must not be null");
        }
        // Not contains(null): immutable lists refuse that question with an exception.
        for (BigDecimal value : values) {
            if (value == null) {
                throw new IllegalArgumentException("Input values must not be null");
            }
        }
    }

    static BigDecimal divide(BigDecimal dividend, int divisor) {
        return dividend.divide(BigDecimal.valueOf(divisor), PRECISION);
    }
}
