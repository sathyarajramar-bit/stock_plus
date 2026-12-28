package com.stockpulse.backtest.core;

import java.math.BigDecimal;

/**
 * The money and exit rules of a simulation.
 *
 * @param initialCapital   cash at the start
 * @param maxPositions     how many stocks may be held at once; each gets an equal, fixed share of the initial capital
 * @param stopLossPercent  a position is sold when the price falls this far below its entry price; null for no stop
 * @param targetPercent    a position is sold when the price rises this far above its entry price; null for no target
 * @param maxHoldingDays   a position is sold at the close of this trading day, counting the entry day as the first
 * @param brokeragePercent brokerage per order, in percent of its amount
 * @param taxesPercent     taxes and other statutory charges per order, in percent of its amount
 * @param slippagePercent  how much worse than the quoted price an order is filled, in percent
 */
public record BacktestSettings(BigDecimal initialCapital, int maxPositions, BigDecimal stopLossPercent,
                               BigDecimal targetPercent, int maxHoldingDays, BigDecimal brokeragePercent,
                               BigDecimal taxesPercent, BigDecimal slippagePercent) {

    public BacktestSettings {
        require(initialCapital != null && initialCapital.signum() > 0, "The initial capital must be more than zero");
        require(maxPositions >= 1, "At least one position must be allowed");
        require(stopLossPercent == null || (stopLossPercent.signum() > 0
                && stopLossPercent.compareTo(BigDecimal.valueOf(100)) < 0), "The stop loss must be between 0 and 100 percent");
        require(targetPercent == null || targetPercent.signum() > 0, "The target must be more than zero percent");
        require(maxHoldingDays >= 1, "A position is held for at least one day");
        require(notNegative(brokeragePercent) && notNegative(taxesPercent) && notNegative(slippagePercent),
                "Brokerage, taxes and slippage cannot be negative");
        require(slippagePercent.compareTo(BigDecimal.valueOf(100)) < 0, "Slippage must be below 100 percent");
    }

    private static boolean notNegative(BigDecimal value) {
        return value != null && value.signum() >= 0;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
