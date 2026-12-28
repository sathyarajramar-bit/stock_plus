package com.stockpulse.scoring.core;

import java.math.BigDecimal;
import java.util.List;

/**
 * The score of one stock on one day.
 *
 * @param score           0 to 100 with two decimals; null when too little could be rated
 * @param classification  null when there is no score
 * @param coveragePercent share of the profile's total weight that could be rated
 * @param components      every component with a weight above 0, in the order of {@link ScoreComponent}
 */
public record ScoreResult(BigDecimal score, Classification classification, int coveragePercent,
                          List<ComponentScore> components) {

    public ScoreResult {
        components = List.copyOf(components);
    }

    public boolean scored() {
        return score != null;
    }
}
