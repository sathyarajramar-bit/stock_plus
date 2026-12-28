package com.stockpulse.scoring.core;

import com.stockpulse.pattern.core.PatternDirection;
import com.stockpulse.screener.core.DayValues;
import com.stockpulse.screener.core.PatternHit;
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.screener.core.StockSnapshot;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Rates a stock on one day from 0 to 100.
 *
 * <p>Each component is rated from 0 to 100 points by a fixed rule (stated in
 * words in {@link ScoreComponent}). The score is the average of the points,
 * weighted by the profile. A component whose data is not stored is left out of
 * the average and not counted as a low or middling rating; when the components
 * that could be rated carry less than half of the total weight, no score is given.
 *
 * <p>Like the screener, the calculator reads only the snapshot, which ends on
 * the scored day: a score never depends on later prices. Higher points mean
 * that more of the conditions traditionally read as favourable were met on
 * that day. That is a description of the past, not a forecast.
 */
public final class ScoreCalculator {

    /** Below this share of rated weight, a score would rest on too little. */
    public static final int MIN_COVERAGE_PERCENT = 50;
    /** How far back the pattern component looks, in trading days. */
    public static final int PATTERN_DAYS = 3;
    /** The risk side of risk/reward: this many average true ranges below the close. */
    public static final BigDecimal RISK_ATR_MULTIPLE = BigDecimal.valueOf(2);
    /** The reward-to-risk ratio that earns full points. */
    public static final BigDecimal FULL_POINTS_RATIO = BigDecimal.valueOf(3);

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal HIGH_VOLUME = new BigDecimal("1.5");
    private static final List<ScreenField> HIGH_LEVELS =
            List.of(ScreenField.HIGHEST_HIGH_20, ScreenField.HIGHEST_HIGH_50, ScreenField.HIGHEST_HIGH_250);

    private ScoreCalculator() {
    }

    public static ScoreResult score(ScoringProfile profile, StockSnapshot snapshot) {
        List<ComponentScore> components = new ArrayList<>();
        long weightedPoints = 0;
        int ratedWeight = 0;
        for (ScoreComponent component : ScoreComponent.values()) {
            int weight = profile.weight(component);
            if (weight == 0) {
                continue;
            }
            Rating rating = rate(component, snapshot);
            components.add(new ComponentScore(component, rating.points(), weight, rating.explanation()));
            if (rating.points() != null) {
                weightedPoints += (long) rating.points() * weight;
                ratedWeight += weight;
            }
        }
        int coverage = ratedWeight * 100 / profile.totalWeight();
        if (ratedWeight == 0 || coverage < MIN_COVERAGE_PERCENT) {
            return new ScoreResult(null, null, coverage, components);
        }
        BigDecimal score = BigDecimal.valueOf(weightedPoints)
                .divide(BigDecimal.valueOf(ratedWeight), 2, RoundingMode.HALF_UP);
        return new ScoreResult(score, profile.classify(score), coverage, components);
    }

    /** @param points null when the component cannot be rated */
    private record Rating(Integer points, String explanation) {
    }

    private static Rating rate(ScoreComponent component, StockSnapshot snapshot) {
        return switch (component) {
            case RSI -> rsi(snapshot.current());
            case MACD -> macd(snapshot);
            case EMA_TREND -> emaTrend(snapshot);
            case VOLUME -> volume(snapshot.current());
            case PATTERN -> pattern(snapshot);
            case BREAKOUT -> breakout(snapshot.current());
            case RISK_REWARD -> riskReward(snapshot.current());
        };
    }

    // --- RSI -------------------------------------------------------------------------------------

    private static Rating rsi(DayValues day) {
        BigDecimal rsi = day.get(ScreenField.RSI_14);
        if (rsi == null) {
            return missing("RSI (14)");
        }
        double value = rsi.doubleValue();
        int points;
        String reading;
        if (value <= 30) {
            points = 20;
            reading = "at or below 30, traditionally called oversold";
        } else if (value < 50) {
            points = interpolate(value, 30, 20, 50, 50);
            reading = "between 30 and 50: losses outweighed gains over 14 days";
        } else if (value < 65) {
            points = interpolate(value, 50, 50, 65, 100);
            reading = "between 50 and 65: gains outweighed losses over 14 days";
        } else if (value <= 70) {
            points = 100;
            reading = "between 65 and 70: gains clearly outweighed losses over 14 days";
        } else {
            points = value >= 85 ? 40 : interpolate(value, 70, 100, 85, 40);
            reading = "above 70, traditionally called overbought";
        }
        return new Rating(points, "RSI (14) is " + plain(rsi) + ", " + reading + ".");
    }

    // --- MACD ------------------------------------------------------------------------------------

    private static Rating macd(StockSnapshot snapshot) {
        BigDecimal line = snapshot.current().get(ScreenField.MACD);
        BigDecimal signal = snapshot.current().get(ScreenField.MACD_SIGNAL);
        if (line == null || signal == null) {
            return missing("The MACD signal line");
        }
        String figures = "MACD line " + plain(line) + ", signal line " + plain(signal) + ".";
        int cross = cross(snapshot, ScreenField.MACD, ScreenField.MACD_SIGNAL);
        if (cross > 0) {
            return new Rating(100, "The MACD line crossed above its signal line on this day. " + figures);
        }
        if (cross < 0) {
            return new Rating(0, "The MACD line crossed below its signal line on this day. " + figures);
        }
        boolean aboveSignal = line.compareTo(signal) > 0;
        boolean aboveZero = line.signum() > 0;
        if (aboveSignal) {
            return new Rating(aboveZero ? 85 : 70, "The MACD line is above its signal line and "
                    + (aboveZero ? "above" : "not above") + " zero. " + figures);
        }
        return new Rating(aboveZero ? 35 : 15, "The MACD line is at or below its signal line and "
                + (aboveZero ? "above" : "not above") + " zero. " + figures);
    }

    // --- EMA trend -------------------------------------------------------------------------------

    private static Rating emaTrend(StockSnapshot snapshot) {
        DayValues day = snapshot.current();
        BigDecimal close = day.get(ScreenField.CLOSE);
        BigDecimal fast = day.get(ScreenField.EMA_20);
        BigDecimal slow = day.get(ScreenField.EMA_50);
        if (close == null || fast == null || slow == null) {
            return missing("EMA (50)");
        }
        String figures = "Close " + plain(close) + ", EMA (20) " + plain(fast) + ", EMA (50) " + plain(slow) + ".";
        int cross = cross(snapshot, ScreenField.EMA_20, ScreenField.EMA_50);
        if (cross > 0) {
            return new Rating(100, "EMA (20) crossed above EMA (50) on this day. " + figures);
        }
        if (cross < 0) {
            return new Rating(0, "EMA (20) crossed below EMA (50) on this day. " + figures);
        }
        boolean fastAboveSlow = fast.compareTo(slow) > 0;
        boolean closeAboveFast = close.compareTo(fast) > 0;
        if (fastAboveSlow) {
            return closeAboveFast
                    ? new Rating(90, "The close is above EMA (20), and EMA (20) is above EMA (50). " + figures)
                    : new Rating(65, "EMA (20) is above EMA (50), but the close is not above EMA (20). " + figures);
        }
        return closeAboveFast
                ? new Rating(40, "EMA (20) is at or below EMA (50), but the close is above EMA (20). " + figures)
                : new Rating(15, "EMA (20) is at or below EMA (50), and the close is not above EMA (20). "
                + figures);
    }

    // --- volume ----------------------------------------------------------------------------------

    private static Rating volume(DayValues day) {
        BigDecimal volume = day.get(ScreenField.VOLUME);
        BigDecimal average = day.get(ScreenField.AVG_VOLUME_20);
        BigDecimal change = day.get(ScreenField.CHANGE_PERCENT);
        if (volume == null || average == null || average.signum() == 0) {
            return missing("The 20-day average volume");
        }
        if (change == null) {
            return missing("The previous close");
        }
        BigDecimal ratio = volume.divide(average, 2, RoundingMode.HALF_UP);
        boolean high = volume.compareTo(average.multiply(HIGH_VOLUME)) >= 0;
        boolean atLeastAverage = volume.compareTo(average) >= 0;
        String size = "volume was " + ratio.toPlainString() + " times its 20-day average";
        if (change.signum() == 0) {
            return new Rating(50, "The close did not change; " + size + ".");
        }
        if (change.signum() > 0) {
            return new Rating(high ? 100 : atLeastAverage ? 75 : 55,
                    "The close rose " + plain(change) + "% and " + size + ".");
        }
        return new Rating(high ? 0 : atLeastAverage ? 25 : 45,
                "The close fell " + plain(change.abs()) + "% and " + size + ".");
    }

    // --- patterns --------------------------------------------------------------------------------

    private static Rating pattern(StockSnapshot snapshot) {
        List<LocalDate> days = snapshot.recentDates();
        LocalDate earliest = days.get(Math.min(PATTERN_DAYS, days.size()) - 1);
        List<String> bullish = new ArrayList<>();
        List<String> bearish = new ArrayList<>();
        for (PatternHit hit : snapshot.patterns()) {
            if (hit.date().isBefore(earliest) || hit.date().isAfter(snapshot.current().date())) {
                continue;
            }
            String seen = hit.pattern().displayName() + " on " + hit.date();
            if (hit.pattern().direction() == PatternDirection.BULLISH) {
                bullish.add(seen);
            } else if (hit.pattern().direction() == PatternDirection.BEARISH) {
                bearish.add(seen);
            }
        }
        String window = "in the last " + PATTERN_DAYS + " trading days";
        if (bullish.isEmpty() && bearish.isEmpty()) {
            return new Rating(50, "No pattern with a bullish or bearish reading completed " + window + ".");
        }
        if (!bullish.isEmpty() && !bearish.isEmpty()) {
            return new Rating(50, "Patterns of both readings completed " + window + ": "
                    + String.join(", ", bullish) + "; " + String.join(", ", bearish) + ".");
        }
        return bearish.isEmpty()
                ? new Rating(100, "Bullish reading: " + String.join(", ", bullish) + ".")
                : new Rating(0, "Bearish reading: " + String.join(", ", bearish) + ".");
    }

    // --- breakout --------------------------------------------------------------------------------

    private static Rating breakout(DayValues day) {
        BigDecimal close = day.get(ScreenField.CLOSE);
        BigDecimal high = day.get(ScreenField.HIGHEST_HIGH_20);
        BigDecimal low = day.get(ScreenField.LOWEST_LOW_20);
        if (close == null || high == null || low == null) {
            return missing("The 20-day high");
        }
        String figures = "Close " + plain(close) + ", 20-day high " + plain(high) + ", 20-day low " + plain(low) + ".";
        if (close.compareTo(high) > 0) {
            BigDecimal volume = day.get(ScreenField.VOLUME);
            BigDecimal average = day.get(ScreenField.AVG_VOLUME_20);
            boolean confirmed = volume != null && average != null && volume.compareTo(average) >= 0;
            return confirmed
                    ? new Rating(100, "The close is above the 20-day high, on at least average volume. " + figures)
                    : new Rating(80, "The close is above the 20-day high, on below-average volume. " + figures);
        }
        if (close.compareTo(low) < 0) {
            return new Rating(0, "The close is below the 20-day low. " + figures);
        }
        BigDecimal range = high.subtract(low);
        double position = range.signum() == 0
                ? 0.5
                : close.subtract(low).divide(range, 4, RoundingMode.HALF_UP).doubleValue();
        int points = (int) Math.round(20 + 50 * position);
        return new Rating(points, "The close lies " + Math.round(position * 100) + "% of the way up the range of "
                + "the 20 days before. " + figures);
    }

    // --- risk/reward -----------------------------------------------------------------------------

    private static Rating riskReward(DayValues day) {
        BigDecimal close = day.get(ScreenField.CLOSE);
        BigDecimal atr = day.get(ScreenField.ATR_14);
        if (close == null || atr == null || atr.signum() == 0) {
            return missing("ATR (14)");
        }
        ScreenField levelField = null;
        BigDecimal level = null;
        boolean anyLevel = false;
        for (ScreenField field : HIGH_LEVELS) {
            BigDecimal candidate = day.get(field);
            anyLevel |= candidate != null;
            if (candidate != null && candidate.compareTo(close) > 0 && (level == null || candidate.compareTo(level) < 0)) {
                level = candidate;
                levelField = field;
            }
        }
        if (!anyLevel) {
            return missing("The 20-day high");
        }
        if (level == null) {
            return new Rating(null, "Not rated: the close (" + plain(close) + ") is at or above every stored high "
                    + "level, so there is no level above it to measure a reward to.");
        }
        BigDecimal reward = level.subtract(close);
        BigDecimal risk = atr.multiply(RISK_ATR_MULTIPLE);
        BigDecimal ratio = reward.divide(risk, 2, RoundingMode.HALF_UP);
        int points = ratio.compareTo(FULL_POINTS_RATIO) >= 0
                ? 100
                : ratio.multiply(HUNDRED).divide(FULL_POINTS_RATIO, 0, RoundingMode.HALF_UP).intValue();
        return new Rating(points, "Reward " + plain(reward) + " (up to the " + levelField.label() + " of "
                + plain(level) + ") against risk " + plain(risk) + " (twice the ATR of " + plain(atr)
                + "): a ratio of " + ratio.toPlainString() + ".");
    }

    // --- shared ----------------------------------------------------------------------------------

    /**
     * Whether the first field crossed the second on the scored day: 1 for a cross above, -1 for a
     * cross below, 0 for neither or when the previous day is not known. Same rule as the screener:
     * at or below the day before and above on the day is a cross above.
     */
    private static int cross(StockSnapshot snapshot, ScreenField first, ScreenField second) {
        DayValues before = snapshot.previous();
        if (before == null || before.get(first) == null || before.get(second) == null) {
            return 0;
        }
        int orderBefore = before.get(first).compareTo(before.get(second));
        int orderNow = snapshot.current().get(first).compareTo(snapshot.current().get(second));
        if (orderBefore <= 0 && orderNow > 0) {
            return 1;
        }
        return orderBefore >= 0 && orderNow < 0 ? -1 : 0;
    }

    /** The points at {@code value} on the straight line from (fromValue, fromPoints) to (toValue, toPoints). */
    private static int interpolate(double value, double fromValue, int fromPoints, double toValue, int toPoints) {
        return (int) Math.round(fromPoints + (value - fromValue) / (toValue - fromValue) * (toPoints - fromPoints));
    }

    private static Rating missing(String what) {
        return new Rating(null, "Not rated: " + lowerFirstUnlessName(what) + " is not available on this day; the "
                + "stored history is too short for it.");
    }

    private static String lowerFirstUnlessName(String what) {
        return what.startsWith("The ") ? "the " + what.substring(4) : what;
    }

    private static String plain(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
