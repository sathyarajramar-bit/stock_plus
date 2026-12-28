package com.stockpulse.scoring.core;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * What is configurable about a score.
 *
 * @param weights      how much each component counts, 0 to 100; 0 leaves a component out
 * @param strongMin    lowest score classified as a strong candidate
 * @param potentialMin lowest score classified as a potential candidate
 * @param neutralMin   lowest score classified as neutral; anything lower is a weak candidate
 */
public record ScoringProfile(Map<ScoreComponent, Integer> weights, int strongMin, int potentialMin, int neutralMin) {

    public static final int MAX_WEIGHT = 100;

    public ScoringProfile {
        EnumMap<ScoreComponent, Integer> copy = new EnumMap<>(ScoreComponent.class);
        int total = 0;
        for (ScoreComponent component : ScoreComponent.values()) {
            Integer weight = weights == null ? null : weights.get(component);
            if (weight == null) {
                throw new IllegalArgumentException("A weight is needed for " + component.label() + ".");
            }
            if (weight < 0 || weight > MAX_WEIGHT) {
                throw new IllegalArgumentException("The weight of " + component.label() + " must be between 0 and "
                        + MAX_WEIGHT + ".");
            }
            copy.put(component, weight);
            total += weight;
        }
        if (total == 0) {
            throw new IllegalArgumentException("At least one component needs a weight above 0.");
        }
        if (neutralMin < 1 || potentialMin <= neutralMin || strongMin <= potentialMin || strongMin > 100) {
            throw new IllegalArgumentException("The thresholds must rise from neutral to potential to strong, "
                    + "between 1 and 100.");
        }
        weights = Collections.unmodifiableMap(copy);
    }

    /** The profile the application starts with. */
    public static ScoringProfile standard() {
        EnumMap<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
        weights.put(ScoreComponent.RSI, 15);
        weights.put(ScoreComponent.MACD, 15);
        weights.put(ScoreComponent.EMA_TREND, 20);
        weights.put(ScoreComponent.VOLUME, 10);
        weights.put(ScoreComponent.PATTERN, 10);
        weights.put(ScoreComponent.BREAKOUT, 15);
        weights.put(ScoreComponent.RISK_REWARD, 15);
        return new ScoringProfile(weights, 75, 60, 40);
    }

    public int weight(ScoreComponent component) {
        return weights.get(component);
    }

    public int totalWeight() {
        return weights.values().stream().mapToInt(Integer::intValue).sum();
    }

    public Classification classify(java.math.BigDecimal score) {
        if (score.compareTo(java.math.BigDecimal.valueOf(strongMin)) >= 0) {
            return Classification.STRONG_CANDIDATE;
        }
        if (score.compareTo(java.math.BigDecimal.valueOf(potentialMin)) >= 0) {
            return Classification.POTENTIAL_CANDIDATE;
        }
        return score.compareTo(java.math.BigDecimal.valueOf(neutralMin)) >= 0
                ? Classification.NEUTRAL
                : Classification.WEAK_CANDIDATE;
    }
}
