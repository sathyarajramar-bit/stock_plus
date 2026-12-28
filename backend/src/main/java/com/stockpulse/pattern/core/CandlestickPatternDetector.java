package com.stockpulse.pattern.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Finds candlestick patterns in a series of daily candles.
 *
 * <p>A pattern is reported on the day of its last candle and uses that day and
 * earlier days only, so a detection never depends on what happened afterwards.
 * Reversal patterns also require the trend they are said to reverse: closes
 * must have fallen (or risen) by at least {@link PatternRules#TREND_MIN_CHANGE_PERCENT}
 * percent over the {@link PatternRules#TREND_LOOKBACK} candles before the pattern.
 *
 * <p>A detection states that the candles have a certain shape. Whether the
 * price then turns is a different question, which this class does not answer.
 */
public final class CandlestickPatternDetector {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private CandlestickPatternDetector() {
    }

    /**
     * @param candles one stock's candles, oldest first, one per day
     * @return all occurrences, ordered by the day they complete
     * @throws IllegalArgumentException when the candles are not in strictly ascending date order
     */
    public static List<PatternMatch> detect(List<Candle> candles) {
        requireAscendingDates(candles);
        List<CandleShape> shapes = candles.stream().map(CandleShape::new).toList();
        List<PatternMatch> matches = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) {
            addIfPresent(matches, doji(shapes, i));
            addIfPresent(matches, hammer(shapes, i));
            addIfPresent(matches, shootingStar(shapes, i));
            addIfPresent(matches, bullishEngulfing(shapes, i));
            addIfPresent(matches, bearishEngulfing(shapes, i));
            addIfPresent(matches, morningStar(shapes, i));
            addIfPresent(matches, eveningStar(shapes, i));
        }
        return matches;
    }

    // --- one candle ----------------------------------------------------------------------------

    private static PatternMatch doji(List<CandleShape> shapes, int i) {
        CandleShape day = shapes.get(i);
        if (!day.isDoji()) {
            return null;
        }
        return match(CandlestickPattern.DOJI, day, day,
                "Open %s and close %s are %s apart in a day's range of %s (%s to %s): the body is %s%% of the range."
                        .formatted(price(day.candle().open()), price(day.candle().close()), price(day.body()),
                                price(day.range()), price(day.candle().low()), price(day.candle().high()),
                                share(day.body(), day.range())));
    }

    private static PatternMatch hammer(List<CandleShape> shapes, int i) {
        CandleShape day = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i);
        if (!isDecline(trend) || !hasSmallBodyWithLongShadow(day, day.lowerShadow(), day.upperShadow())) {
            return null;
        }
        return match(CandlestickPattern.HAMMER, day, day,
                ("The price fell to %s during the day and closed at %s, near the high of %s. The lower shadow (%s) "
                        + "is %s times the body (%s). %s")
                        .formatted(price(day.candle().low()), price(day.candle().close()),
                                price(day.candle().high()), price(day.lowerShadow()),
                                multiple(day.lowerShadow(), day.body()), price(day.body()), trendSentence(trend)));
    }

    private static PatternMatch shootingStar(List<CandleShape> shapes, int i) {
        CandleShape day = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i);
        if (!isRise(trend) || !hasSmallBodyWithLongShadow(day, day.upperShadow(), day.lowerShadow())) {
            return null;
        }
        return match(CandlestickPattern.SHOOTING_STAR, day, day,
                ("The price rose to %s during the day and closed at %s, near the low of %s. The upper shadow (%s) "
                        + "is %s times the body (%s). %s")
                        .formatted(price(day.candle().high()), price(day.candle().close()),
                                price(day.candle().low()), price(day.upperShadow()),
                                multiple(day.upperShadow(), day.body()), price(day.body()), trendSentence(trend)));
    }

    /**
     * A body that is small but not a doji, a long shadow on one side and next to
     * none on the other.
     */
    private static boolean hasSmallBodyWithLongShadow(CandleShape day, BigDecimal longShadow, BigDecimal shortShadow) {
        BigDecimal range = day.range();
        BigDecimal body = day.body();
        return range.signum() > 0
                && !day.isDoji()
                && body.compareTo(range.multiply(PatternRules.STAR_MAX_BODY_SHARE)) <= 0
                && longShadow.compareTo(body.multiply(PatternRules.LONG_SHADOW_BODY_MULTIPLE)) >= 0
                && shortShadow.compareTo(range.multiply(PatternRules.SHORT_SHADOW_MAX_SHARE)) <= 0;
    }

    // --- two candles ---------------------------------------------------------------------------

    private static PatternMatch bullishEngulfing(List<CandleShape> shapes, int i) {
        if (i < 1) {
            return null;
        }
        CandleShape first = shapes.get(i - 1);
        CandleShape second = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i - 1);
        if (!isDecline(trend) || !first.isFalling() || first.isDoji() || !second.isRising()
                || !engulfs(second, first)) {
            return null;
        }
        return match(CandlestickPattern.BULLISH_ENGULFING, first, second,
                ("A falling candle on %s (open %s, close %s) was followed by a rising candle (open %s, close %s) "
                        + "whose body covers it completely. %s")
                        .formatted(day(first), price(first.candle().open()), price(first.candle().close()),
                                price(second.candle().open()), price(second.candle().close()), trendSentence(trend)));
    }

    private static PatternMatch bearishEngulfing(List<CandleShape> shapes, int i) {
        if (i < 1) {
            return null;
        }
        CandleShape first = shapes.get(i - 1);
        CandleShape second = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i - 1);
        if (!isRise(trend) || !first.isRising() || first.isDoji() || !second.isFalling()
                || !engulfs(second, first)) {
            return null;
        }
        return match(CandlestickPattern.BEARISH_ENGULFING, first, second,
                ("A rising candle on %s (open %s, close %s) was followed by a falling candle (open %s, close %s) "
                        + "whose body covers it completely. %s")
                        .formatted(day(first), price(first.candle().open()), price(first.candle().close()),
                                price(second.candle().open()), price(second.candle().close()), trendSentence(trend)));
    }

    /** The outer body reaches at least as far as the inner one on both sides, and is larger. */
    private static boolean engulfs(CandleShape outer, CandleShape inner) {
        return outer.bodyTop().compareTo(inner.bodyTop()) >= 0
                && outer.bodyBottom().compareTo(inner.bodyBottom()) <= 0
                && outer.body().compareTo(inner.body()) > 0;
    }

    // --- three candles -------------------------------------------------------------------------

    private static PatternMatch morningStar(List<CandleShape> shapes, int i) {
        if (i < 2) {
            return null;
        }
        CandleShape first = shapes.get(i - 2);
        CandleShape middle = shapes.get(i - 1);
        CandleShape last = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i - 2);
        if (!isDecline(trend) || !first.isFalling() || !hasLongBody(first) || !hasSmallBodyComparedWith(middle, first)
                || middle.bodyTop().compareTo(first.candle().close()) > 0
                || !last.isRising()
                || last.candle().close().multiply(TWO).compareTo(first.twiceBodyMiddle()) <= 0) {
            return null;
        }
        return match(CandlestickPattern.MORNING_STAR, first, last,
                ("A long falling candle on %s (open %s, close %s) was followed by a small-bodied candle at or below "
                        + "its close (body %s to %s), then by a rising candle that closed at %s, above the middle "
                        + "of the first body (%s). %s")
                        .formatted(day(first), price(first.candle().open()), price(first.candle().close()),
                                price(middle.bodyBottom()), price(middle.bodyTop()), price(last.candle().close()),
                                price(first.twiceBodyMiddle().divide(TWO, 2, RoundingMode.HALF_UP)),
                                trendSentence(trend)));
    }

    private static PatternMatch eveningStar(List<CandleShape> shapes, int i) {
        if (i < 2) {
            return null;
        }
        CandleShape first = shapes.get(i - 2);
        CandleShape middle = shapes.get(i - 1);
        CandleShape last = shapes.get(i);
        BigDecimal trend = trendBefore(shapes, i - 2);
        if (!isRise(trend) || !first.isRising() || !hasLongBody(first) || !hasSmallBodyComparedWith(middle, first)
                || middle.bodyBottom().compareTo(first.candle().close()) < 0
                || !last.isFalling()
                || last.candle().close().multiply(TWO).compareTo(first.twiceBodyMiddle()) >= 0) {
            return null;
        }
        return match(CandlestickPattern.EVENING_STAR, first, last,
                ("A long rising candle on %s (open %s, close %s) was followed by a small-bodied candle at or above "
                        + "its close (body %s to %s), then by a falling candle that closed at %s, below the middle "
                        + "of the first body (%s). %s")
                        .formatted(day(first), price(first.candle().open()), price(first.candle().close()),
                                price(middle.bodyBottom()), price(middle.bodyTop()), price(last.candle().close()),
                                price(first.twiceBodyMiddle().divide(TWO, 2, RoundingMode.HALF_UP)),
                                trendSentence(trend)));
    }

    private static boolean hasLongBody(CandleShape candle) {
        return candle.range().signum() > 0
                && candle.body().compareTo(candle.range().multiply(PatternRules.LONG_BODY_MIN_SHARE)) >= 0;
    }

    private static boolean hasSmallBodyComparedWith(CandleShape candle, CandleShape reference) {
        return candle.body().compareTo(reference.body().multiply(PatternRules.MIDDLE_BODY_MAX_SHARE)) <= 0;
    }

    // --- trend ---------------------------------------------------------------------------------

    /**
     * Change of the close, in percent, over the candles before a pattern: from the
     * close {@link PatternRules#TREND_LOOKBACK} candles earlier to the close of the
     * candle just before the pattern.
     *
     * @param firstIndex index of the pattern's first candle
     * @return null when there is not enough history before the pattern
     */
    static BigDecimal trendBefore(List<CandleShape> shapes, int firstIndex) {
        int end = firstIndex - 1;
        int start = end - PatternRules.TREND_LOOKBACK;
        if (start < 0) {
            return null;
        }
        BigDecimal from = shapes.get(start).candle().close();
        BigDecimal to = shapes.get(end).candle().close();
        return to.subtract(from).multiply(HUNDRED).divide(from, 2, RoundingMode.HALF_UP);
    }

    private static boolean isDecline(BigDecimal trend) {
        return trend != null && trend.compareTo(PatternRules.TREND_MIN_CHANGE_PERCENT.negate()) <= 0;
    }

    private static boolean isRise(BigDecimal trend) {
        return trend != null && trend.compareTo(PatternRules.TREND_MIN_CHANGE_PERCENT) >= 0;
    }

    private static String trendSentence(BigDecimal trend) {
        return "Over the %d trading days before, the close had %s %s%%."
                .formatted(PatternRules.TREND_LOOKBACK, trend.signum() < 0 ? "fallen" : "risen",
                        trend.abs().toPlainString());
    }

    // --- helpers -------------------------------------------------------------------------------

    private static PatternMatch match(CandlestickPattern pattern, CandleShape first, CandleShape last, String text) {
        return new PatternMatch(pattern, first.candle().date(), last.candle().date(), text);
    }

    private static void addIfPresent(List<PatternMatch> matches, PatternMatch match) {
        if (match != null) {
            matches.add(match);
        }
    }

    private static String day(CandleShape shape) {
        return DAY.format(shape.candle().date());
    }

    private static String price(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** {@code part} as a percentage of {@code whole}, one decimal. */
    private static String share(BigDecimal part, BigDecimal whole) {
        return part.multiply(HUNDRED).divide(whole, 1, RoundingMode.HALF_UP).toPlainString();
    }

    /** How many times {@code divisor} fits into {@code value}, one decimal. */
    private static String multiple(BigDecimal value, BigDecimal divisor) {
        return value.divide(divisor, 1, RoundingMode.HALF_UP).toPlainString();
    }

    private static void requireAscendingDates(List<Candle> candles) {
        for (int i = 1; i < candles.size(); i++) {
            if (!candles.get(i).date().isAfter(candles.get(i - 1).date())) {
                throw new IllegalArgumentException("Candles must be in ascending date order without repeats: "
                        + candles.get(i - 1).date() + " is followed by " + candles.get(i).date());
            }
        }
    }
}
