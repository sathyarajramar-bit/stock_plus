package com.stockpulse.pattern.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class CandlestickPatternDetectorTest {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 1, 1);

    /** Six falling candles, closes 110 down to 100: a decline of 9.09 % over five days. */
    private static final String[] DECLINE = {
        "111 112 109 110", "109 110 107 108", "107 108 105 106", "105 106 103 104", "103 104 101 102",
        "101 102 99 100"};

    /** Six rising candles, closes 100 up to 110: a rise of 10 % over five days. */
    private static final String[] RISE = {
        "99 101 98 100", "101 103 100 102", "103 105 102 104", "105 107 104 106", "107 109 106 108",
        "109 111 108 110"};

    /** Six candles drifting down by 1 % in total: too little to count as a decline. */
    private static final String[] DRIFT = {
        "100.2 100.4 99.9 100", "100 100.2 99.7 99.8", "99.8 100 99.5 99.6", "99.6 99.8 99.3 99.4",
        "99.4 99.6 99.1 99.2", "99.2 99.4 98.9 99"};

    // --- the lead-ins themselves ---------------------------------------------------------------

    @Test
    void plainTrendsContainNoPattern() {
        assertThat(detect(DECLINE)).isEmpty();
        assertThat(detect(RISE)).isEmpty();
        assertThat(detect(DRIFT)).isEmpty();
    }

    // --- doji ----------------------------------------------------------------------------------

    @Test
    void dojiIsACandleWhoseBodyIsATenthOfItsRangeOrLess() {
        // Body 0.2 in a range of 4: 5 %.
        List<PatternMatch> matches = detect("100 102 98 100.2");

        assertThat(matches).extracting(PatternMatch::pattern).containsExactly(CandlestickPattern.DOJI);
        assertThat(matches.get(0).startDate()).isEqualTo(FIRST_DAY);
        assertThat(matches.get(0).endDate()).isEqualTo(FIRST_DAY);
        assertThat(matches.get(0).explanation()).isEqualTo("Open 100.00 and close 100.20 are 0.20 apart in a day's "
                + "range of 4.00 (98.00 to 102.00): the body is 5.0% of the range.");
    }

    @Test
    void dojiBoundaryIsExactlyATenth() {
        assertThat(detect("100 102 98 100.4")).hasSize(1);
        assertThat(detect("100 102 98 100.41")).isEmpty();
    }

    @Test
    void dojiNeedsNoTrendAndWorksInEitherDirection() {
        assertThat(detect("100.2 102 98 100")).extracting(PatternMatch::pattern)
                .containsExactly(CandlestickPattern.DOJI);
    }

    @Test
    void aCandleWithoutAnyRangeIsNotADoji() {
        assertThat(detect("100 100 100 100")).isEmpty();
    }

    // --- hammer --------------------------------------------------------------------------------

    @Test
    void hammerIsASmallBodyAtTheTopWithALongLowerShadowAfterADecline() {
        // Body 98 to 99 (1.0), range 94 to 99.2 (5.2), lower shadow 4.0, upper shadow 0.2.
        List<PatternMatch> matches = detect(with(DECLINE, "98 99.2 94 99"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::startDate, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.HAMMER, day(6), day(6)));
        assertThat(matches.get(0).explanation()).isEqualTo("The price fell to 94.00 during the day and closed at "
                + "99.00, near the high of 99.20. The lower shadow (4.00) is 4.0 times the body (1.00). Over the 5 "
                + "trading days before, the close had fallen 9.09%.");
    }

    @Test
    void hammerBodyMayRiseOrFall() {
        assertThat(detect(with(DECLINE, "99 99.2 94 98"))).extracting(PatternMatch::pattern)
                .containsExactly(CandlestickPattern.HAMMER);
    }

    @Test
    void hammerShapeWithoutAPrecedingDeclineIsNotAHammer() {
        assertThat(detect(with(DRIFT, "98 99.2 94 99"))).isEmpty();
        assertThat(detect(with(RISE, "98 99.2 94 99"))).isEmpty();
        assertThat(detect("98 99.2 94 99")).isEmpty();
    }

    @Test
    void hammerNeedsALowerShadowOfTwiceTheBody() {
        // Lower shadow 1.9 against a body of 1.0.
        assertThat(detect(with(DECLINE, "98 99.2 96.1 99"))).isEmpty();
    }

    @Test
    void hammerNeedsAlmostNoUpperShadow() {
        // Upper shadow 1.0 in a range of 6.0: more than a tenth.
        assertThat(detect(with(DECLINE, "98 100 94 99"))).isEmpty();
    }

    // --- shooting star -------------------------------------------------------------------------

    @Test
    void shootingStarIsASmallBodyAtTheBottomWithALongUpperShadowAfterARise() {
        // Body 111 to 112 (1.0), range 110.8 to 116 (5.2), upper shadow 4.0, lower shadow 0.2.
        List<PatternMatch> matches = detect(with(RISE, "112 116 110.8 111"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.SHOOTING_STAR, day(6)));
        assertThat(matches.get(0).explanation()).isEqualTo("The price rose to 116.00 during the day and closed at "
                + "111.00, near the low of 110.80. The upper shadow (4.00) is 4.0 times the body (1.00). Over the 5 "
                + "trading days before, the close had risen 10.00%.");
    }

    @Test
    void shootingStarShapeAfterADeclineIsNotAShootingStar() {
        assertThat(detect(with(DECLINE, "112 116 110.8 111"))).isEmpty();
    }

    // --- engulfing -----------------------------------------------------------------------------

    @Test
    void bullishEngulfingIsARisingBodyCoveringTheFallingBodyBeforeItAfterADecline() {
        // Falling body 99 to 97, then rising body 96.5 to 100.
        List<PatternMatch> matches = detect(with(DECLINE, "99 99.5 96.5 97", "96.5 100.5 96 100"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::startDate, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.BULLISH_ENGULFING, day(6), day(7)));
        assertThat(matches.get(0).explanation()).isEqualTo("A falling candle on 7 Jan 2026 (open 99.00, close "
                + "97.00) was followed by a rising candle (open 96.50, close 100.00) whose body covers it "
                + "completely. Over the 5 trading days before, the close had fallen 9.09%.");
    }

    @Test
    void bullishEngulfingNeedsTheWholeBodyCovered() {
        // The rising body stops at 98.5, below the falling candle's open of 99.
        assertThat(detect(with(DECLINE, "99 99.5 96.5 97", "96.5 99 96 98.5"))).isEmpty();
    }

    @Test
    void bullishEngulfingAllowsBodiesThatMeetAtOneEnd() {
        // Opens exactly at the previous close and closes above the previous open.
        assertThat(detect(with(DECLINE, "99 99.5 96.5 97", "97 100.5 96.8 100"))).extracting(PatternMatch::pattern)
                .containsExactly(CandlestickPattern.BULLISH_ENGULFING);
    }

    @Test
    void engulfingNeedsItsTrend() {
        assertThat(detect(with(RISE, "99 99.5 96.5 97", "96.5 100.5 96 100"))).isEmpty();
        assertThat(detect(with(DRIFT, "99 99.5 96.5 97", "96.5 100.5 96 100"))).isEmpty();
    }

    @Test
    void bearishEngulfingIsAFallingBodyCoveringTheRisingBodyBeforeItAfterARise() {
        // Rising body 111 to 113, then falling body 113.5 to 110.
        List<PatternMatch> matches = detect(with(RISE, "111 113.5 110.5 113", "113.5 114 109.5 110"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::startDate, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.BEARISH_ENGULFING, day(6), day(7)));
        assertThat(matches.get(0).explanation()).contains("A rising candle on 7 Jan 2026 (open 111.00, close 113.00)")
                .endsWith("the close had risen 10.00%.");
    }

    @Test
    void twoCandlesOfTheSameDirectionAreNotAnEngulfing() {
        assertThat(detect(with(RISE, "111 113.5 110.5 113", "110 114.5 109.5 114"))).isEmpty();
    }

    // --- stars ---------------------------------------------------------------------------------

    @Test
    void morningStarIsALongFallASmallBodyBelowItAndARecoveryPastTheMiddle() {
        // First body 100 to 94 (middle 97), middle body 93 to 93.5, last close 98.
        List<PatternMatch> matches = detect(with(DECLINE, "100 100.5 93.5 94", "93 93.8 92 93.5", "94 98.5 93.8 98"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::startDate, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.MORNING_STAR, day(6), day(8)));
        assertThat(matches.get(0).explanation()).isEqualTo("A long falling candle on 7 Jan 2026 (open 100.00, "
                + "close 94.00) was followed by a small-bodied candle at or below its close (body 93.00 to 93.50), "
                + "then by a rising candle that closed at 98.00, above the middle of the first body (97.00). Over "
                + "the 5 trading days before, the close had fallen 9.09%.");
    }

    @Test
    void morningStarNeedsTheLastCloseAboveTheMiddleOfTheFirstBody() {
        // Closes at 97, exactly the middle: not above it.
        assertThat(detect(with(DECLINE, "100 100.5 93.5 94", "93 93.8 92 93.5", "94 97.5 93.8 97"))).isEmpty();
    }

    @Test
    void morningStarNeedsASmallMiddleBody() {
        // Middle body 2.0 against a first body of 6.0: more than 30 %.
        assertThat(detect(with(DECLINE, "100 100.5 93.5 94", "92 94.2 91.8 94", "94 98.5 93.8 98")))
                .extracting(PatternMatch::pattern).doesNotContain(CandlestickPattern.MORNING_STAR);
    }

    @Test
    void morningStarNeedsALongFirstBody() {
        // First body 3.0 in a range of 7.0: less than 60 %.
        assertThat(detect(with(DECLINE, "98 100.5 93.5 95", "94 94.8 93 94.5", "95 98.5 94.8 98")))
                .extracting(PatternMatch::pattern).doesNotContain(CandlestickPattern.MORNING_STAR);
    }

    @Test
    void eveningStarIsALongRiseASmallBodyAboveItAndAFallPastTheMiddle() {
        // First body 110 to 116 (middle 113), middle body 116.5 to 117, last close 112.
        List<PatternMatch> matches = detect(with(RISE, "110 116.5 109.5 116", "117 118 116.2 116.5",
                "116 116.2 111.5 112"));

        assertThat(matches).extracting(PatternMatch::pattern, PatternMatch::startDate, PatternMatch::endDate)
                .containsExactly(tuple(CandlestickPattern.EVENING_STAR, day(6), day(8)));
        assertThat(matches.get(0).explanation()).contains("A long rising candle on 7 Jan 2026")
                .contains("closed at 112.00, below the middle of the first body (113.00)");
    }

    @Test
    void eveningStarShapeAfterADeclineIsNotAnEveningStar() {
        assertThat(detect(with(DECLINE, "110 116.5 109.5 116", "117 118 116.2 116.5", "116 116.2 111.5 112")))
                .extracting(PatternMatch::pattern).doesNotContain(CandlestickPattern.EVENING_STAR);
    }

    // --- general properties --------------------------------------------------------------------

    @Test
    void trendIsMeasuredOverTheFiveCandlesBeforeThePattern() {
        List<CandleShape> shapes = candles(DECLINE).stream().map(CandleShape::new).toList();

        // Before index 6: from the close of index 0 (110) to the close of index 5 (100).
        assertThat(CandlestickPatternDetector.trendBefore(shapes, 6)).isEqualByComparingTo("-9.09");
        // Before index 5 there are only five earlier candles: one too few.
        assertThat(CandlestickPatternDetector.trendBefore(shapes, 5)).isNull();
    }

    /**
     * No look-ahead: what is detected up to a day must not change when later
     * days are added. Backtests rely on this.
     */
    @Test
    void detectionsDoNotDependOnLaterDays() {
        List<Candle> candles = randomCandles(3000);
        List<PatternMatch> all = CandlestickPatternDetector.detect(candles);

        assertThat(all).extracting(PatternMatch::pattern).contains(CandlestickPattern.values());
        for (int days : new int[] {1, 7, 50, 333, 1500, 2999}) {
            LocalDate lastDay = candles.get(days - 1).date();

            assertThat(CandlestickPatternDetector.detect(candles.subList(0, days)))
                    .as("history cut after %d days", days)
                    .isEqualTo(all.stream().filter(match -> !match.endDate().isAfter(lastDay)).toList());
        }
    }

    @Test
    void everyMatchSpansAsManyCandlesAsItsPatternHas() {
        List<Candle> candles = randomCandles(3000);
        List<LocalDate> days = candles.stream().map(Candle::date).toList();

        assertThat(CandlestickPatternDetector.detect(candles)).allSatisfy(match -> {
            assertThat(days.indexOf(match.endDate()) - days.indexOf(match.startDate()) + 1)
                    .isEqualTo(match.pattern().candles());
            assertThat(match.explanation()).isNotBlank();
        });
    }

    @Test
    void anEmptyHistoryHasNoPatterns() {
        assertThat(CandlestickPatternDetector.detect(List.of())).isEmpty();
    }

    @Test
    void candlesOutOfOrderAreRejected() {
        List<Candle> reversed = new ArrayList<>(candles(DECLINE));
        java.util.Collections.reverse(reversed);

        assertThatThrownBy(() -> CandlestickPatternDetector.detect(reversed))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- helpers -------------------------------------------------------------------------------

    private static List<PatternMatch> detect(String... openHighLowClose) {
        return CandlestickPatternDetector.detect(candles(openHighLowClose));
    }

    private static String[] with(String[] leadIn, String... pattern) {
        return Stream.concat(Stream.of(leadIn), Stream.of(pattern)).toArray(String[]::new);
    }

    private static LocalDate day(int index) {
        return FIRST_DAY.plusDays(index);
    }

    /** Candles on consecutive days from "open high low close" quadruples. */
    private static List<Candle> candles(String... openHighLowClose) {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < openHighLowClose.length; i++) {
            String[] parts = openHighLowClose[i].trim().split("\\s+");
            candles.add(new Candle(day(i), new BigDecimal(parts[0]), new BigDecimal(parts[1]),
                    new BigDecimal(parts[2]), new BigDecimal(parts[3]), 1_000));
        }
        return candles;
    }

    /** A reproducible series with gaps, trends and shadows of all sizes. */
    private static List<Candle> randomCandles(int days) {
        Random random = new Random(42);
        List<Candle> candles = new ArrayList<>();
        double close = 500;
        for (int i = 0; i < days; i++) {
            double open = close * (1 + 0.006 * random.nextGaussian());
            close = Math.max(20, open * (1 + 0.018 * random.nextGaussian()));
            double high = Math.max(open, close) * (1 + 0.012 * Math.abs(random.nextGaussian()));
            double low = Math.min(open, close) * (1 - 0.012 * Math.abs(random.nextGaussian()));
            candles.add(new Candle(day(i), price(open), price(high), price(low), price(close), 1_000));
        }
        return candles;
    }

    private static BigDecimal price(double value) {
        return BigDecimal.valueOf(Math.round(value * 100), 2);
    }
}
