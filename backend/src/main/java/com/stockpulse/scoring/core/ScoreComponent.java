package com.stockpulse.scoring.core;

/**
 * The parts a score is made of. Each is rated from 0 to 100 points by
 * {@link ScoreCalculator}; {@code rule} states that rating in words and is
 * shown to users, so it must be kept in step with the calculator.
 */
public enum ScoreComponent {

    RSI("RSI", "Momentum by the 14-day RSI.",
            "20 points up to an RSI of 30, rising to 50 points at 50 and to 100 points at 65. 100 points from "
                    + "65 to 70. Above 70 the points fall again, to 40 at an RSI of 85 and beyond."),
    MACD("MACD", "The MACD line against its signal line.",
            "100 points on the day the MACD line crosses above its signal line. 85 when it is above the signal "
                    + "line and above zero, 70 when above the signal line but below zero. 35 when at or below "
                    + "the signal line but above zero, 15 when below both. 0 on the day it crosses below."),
    EMA_TREND("EMA trend", "The close, the 20-day EMA and the 50-day EMA against each other.",
            "100 points on the day EMA 20 crosses above EMA 50. 90 when the close is above EMA 20 and EMA 20 "
                    + "above EMA 50. 65 when EMA 20 is above EMA 50 but the close is not above EMA 20. 40 when "
                    + "EMA 20 is at or below EMA 50 but the close is above EMA 20. 15 otherwise. 0 on the day "
                    + "EMA 20 crosses below EMA 50."),
    VOLUME("Volume confirmation", "The day's volume against its 20-day average, and the direction of the day.",
            "On a day that closed higher: 100 points at 1.5 times the average volume or more, 75 at the average "
                    + "or more, 55 below it. On a day that closed lower: 0 at 1.5 times the average or more, 25 "
                    + "at the average or more, 45 below it. 50 when the close did not change."),
    PATTERN("Candlestick patterns", "Patterns completed in the last 3 trading days, by their traditional reading.",
            "100 points when only patterns with a bullish reading completed, 0 when only patterns with a "
                    + "bearish reading did, 50 when both or neither did."),
    BREAKOUT("Breakout", "The close against the highest high and lowest low of the 20 trading days before.",
            "100 points when the close is above the 20-day high on at least average volume, 80 when above it on "
                    + "less. 0 when the close is below the 20-day low. In between, 20 to 70 points by how far up "
                    + "the range the close lies."),
    RISK_REWARD("Risk/reward", "The distance up to the nearest stored high level against a distance down of "
            + "twice the average true range.",
            "Reward is the distance from the close to the nearest of the 20-, 50- and 250-day highs above it; "
                    + "risk is twice the 14-day ATR. A ratio of 3 or more gives 100 points, less gives "
                    + "proportionally fewer. Not rated when the close is at or above all three highs.");

    private final String label;
    private final String description;
    private final String rule;

    ScoreComponent(String label, String description, String rule) {
        this.label = label;
        this.description = description;
        this.rule = rule;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public String rule() {
        return rule;
    }
}
