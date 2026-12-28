package com.stockpulse.screener.core;

/**
 * One condition checked against one stock.
 *
 * @param detail what was found, with the figures, as a sentence
 */
public record ConditionResult(ScreenCondition condition, ConditionOutcome outcome, String detail) {
}
