package com.stockpulse.scoring.core;

/**
 * The research classification a score falls into. It summarises how many of
 * the scored technical conditions a stock met on a day. It is not a
 * recommendation to buy or sell and says nothing certain about the future.
 */
public enum Classification {

    STRONG_CANDIDATE("Strong Candidate"),
    POTENTIAL_CANDIDATE("Potential Candidate"),
    NEUTRAL("Neutral"),
    WEAK_CANDIDATE("Weak Candidate");

    private final String label;

    Classification(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
