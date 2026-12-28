package com.stockpulse.scoring.core;

/**
 * The rating of one component for one stock and day.
 *
 * @param points      0 to 100; null when the data the component needs is not stored
 * @param weight      the component's weight in the profile
 * @param explanation what was found, with the figures
 */
public record ComponentScore(ScoreComponent component, Integer points, int weight, String explanation) {

    public boolean rated() {
        return points != null;
    }
}
