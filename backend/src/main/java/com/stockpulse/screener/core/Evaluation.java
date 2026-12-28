package com.stockpulse.screener.core;

import java.util.List;

/**
 * A screen checked against one stock.
 *
 * @param matched    whether the stock passes the screen
 * @param conditions every condition of the screen, in the order it is written, with what was found
 */
public record Evaluation(boolean matched, List<ConditionResult> conditions) {

    public Evaluation {
        conditions = List.copyOf(conditions);
    }

    /** True when at least one condition could not be checked for lack of data. */
    public boolean missingData() {
        return conditions.stream().anyMatch(result -> result.outcome() == ConditionOutcome.NO_DATA);
    }

    /** The findings of the conditions the stock meets. */
    public List<String> metDetails() {
        return conditions.stream().filter(result -> result.outcome() == ConditionOutcome.MET)
                .map(ConditionResult::detail).toList();
    }
}
