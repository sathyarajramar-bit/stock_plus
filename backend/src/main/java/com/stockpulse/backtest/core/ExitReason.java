package com.stockpulse.backtest.core;

/** Why a simulated position was sold. */
public enum ExitReason {
    STOP_LOSS("Stop loss"),
    TARGET("Target"),
    TIME("Holding period over"),
    /** The tested period ended while the position was open; it is valued at its last close. */
    END_OF_DATA("End of the tested period");

    private final String label;

    ExitReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
