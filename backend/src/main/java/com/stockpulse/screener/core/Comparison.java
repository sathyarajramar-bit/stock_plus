package com.stockpulse.screener.core;

/**
 * Compares a field with a number or with another field, for example
 * "RSI (14) is below 30" or "MACD line crossed above MACD signal line".
 */
public record Comparison(ScreenField field, ComparisonOperator operator, Operand operand) implements ScreenCondition {

    public Comparison {
        if (field == null || operator == null || operand == null) {
            throw new InvalidScreenException("A comparison needs a field, an operator and something to compare with.");
        }
    }

    @Override
    public String describe() {
        return field.label() + " " + operator.phrase() + " " + operand.describe();
    }
}
