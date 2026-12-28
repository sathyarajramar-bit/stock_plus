package com.stockpulse.screener.core;

/** How the left side of a comparison relates to the right side. */
public enum ComparisonOperator {

    GREATER_THAN("is above", false),
    GREATER_OR_EQUAL("is at or above", false),
    LESS_THAN("is below", false),
    LESS_OR_EQUAL("is at or below", false),
    /** At or below on the previous trading day, above on the day itself. */
    CROSSES_ABOVE("crossed above", true),
    /** At or above on the previous trading day, below on the day itself. */
    CROSSES_BELOW("crossed below", true);

    private final String phrase;
    private final boolean cross;

    ComparisonOperator(String phrase, boolean cross) {
        this.phrase = phrase;
        this.cross = cross;
    }

    public String phrase() {
        return phrase;
    }

    /** A cross looks at two days; every other operator at one. */
    public boolean isCross() {
        return cross;
    }
}
