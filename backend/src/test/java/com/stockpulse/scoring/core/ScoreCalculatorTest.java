package com.stockpulse.scoring.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.screener.core.DayValues;
import com.stockpulse.screener.core.PatternHit;
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.screener.core.StockSnapshot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScoreCalculatorTest {

    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 6, 10);
    private static final LocalDate THURSDAY = LocalDate.of(2026, 6, 11);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 6, 12);

    // --- components ------------------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({"10, 20", "30, 20", "40, 35", "50, 50", "57.5, 75", "65, 100", "70, 100", "77.5, 70", "85, 40",
            "99, 40"})
    void rsiEarnsMostBetween65And70AndLessOnEitherSide(String rsi, int points) {
        assertThat(points(ScoreComponent.RSI, today(ScreenField.RSI_14, rsi))).isEqualTo(points);
    }

    @Test
    void rsiExplainsItsReading() {
        assertThat(explanation(ScoreComponent.RSI, today(ScreenField.RSI_14, "58.6912")))
                .isEqualTo("RSI (14) is 58.69, between 50 and 65: gains outweighed losses over 14 days.");
        assertThat(explanation(ScoreComponent.RSI, today(ScreenField.RSI_14, "74")))
                .isEqualTo("RSI (14) is 74.00, above 70, traditionally called overbought.");
    }

    @ParameterizedTest
    // macd, signal, macd the day before, signal the day before -> points
    @CsvSource({
            "0.3, 0.1, -0.5, -0.2, 100",   // crossed above
            "0.3, 0.1, 0.1, 0.1, 100",     // touched the day before, above now
            "0.3, 0.1, 0.2, 0.1, 85",      // above signal and zero
            "-0.1, -0.3, -0.2, -0.4, 70",  // above signal, below zero
            "0.2, 0.4, 0.3, 0.5, 35",      // below signal, above zero
            "-0.4, -0.2, -0.5, -0.3, 15",  // below both
            "0.1, 0.3, 0.5, 0.2, 0"})      // crossed below
    void macdIsRatedByItsPositionAgainstTheSignalLine(String macd, String signal, String macdBefore,
                                                      String signalBefore, int points) {
        StockSnapshot snapshot = snapshot(day(FRIDAY, ScreenField.MACD, macd, ScreenField.MACD_SIGNAL, signal),
                day(THURSDAY, ScreenField.MACD, macdBefore, ScreenField.MACD_SIGNAL, signalBefore));

        assertThat(points(ScoreComponent.MACD, snapshot)).isEqualTo(points);
    }

    @Test
    void withoutThePreviousDayACrossIsNotAssumed() {
        StockSnapshot snapshot = today(ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL, "0.1");

        assertThat(points(ScoreComponent.MACD, snapshot)).isEqualTo(85);
        assertThat(explanation(ScoreComponent.MACD, snapshot)).isEqualTo("The MACD line is above its signal line "
                + "and above zero. MACD line 0.30, signal line 0.10.");
    }

    @ParameterizedTest
    // close, ema20, ema50, ema20 before, ema50 before -> points
    @CsvSource({
            "105, 101, 100, 99, 100, 100",  // crossed above
            "105, 102, 100, 101, 100, 90",  // close > ema20 > ema50
            "101, 102, 100, 101, 100, 65",  // ema20 > ema50, close below ema20
            "99, 98, 100, 97, 100, 40",     // ema20 below ema50, close above ema20
            "95, 98, 100, 97, 100, 15",     // all below
            "95, 99, 100, 101, 100, 0"})    // crossed below
    void theEmaTrendIsRatedByTheOrderOfCloseAndAverages(String close, String fast, String slow, String fastBefore,
                                                        String slowBefore, int points) {
        StockSnapshot snapshot = snapshot(
                day(FRIDAY, ScreenField.CLOSE, close, ScreenField.EMA_20, fast, ScreenField.EMA_50, slow),
                day(THURSDAY, ScreenField.CLOSE, close, ScreenField.EMA_20, fastBefore, ScreenField.EMA_50,
                        slowBefore));

        assertThat(points(ScoreComponent.EMA_TREND, snapshot)).isEqualTo(points);
    }

    @ParameterizedTest
    // change %, volume, average volume -> points
    @CsvSource({"1.2, 1500, 1000, 100", "1.2, 1499, 1000, 75", "1.2, 1000, 1000, 75", "1.2, 999, 1000, 55",
            "-1.2, 1500, 1000, 0", "-1.2, 1000, 1000, 25", "-1.2, 999, 1000, 45", "0, 5000, 1000, 50"})
    void volumeCountsForTheDirectionOfTheDay(String change, String volume, String average, int points) {
        StockSnapshot snapshot = today(ScreenField.CHANGE_PERCENT, change, ScreenField.VOLUME, volume,
                ScreenField.AVG_VOLUME_20, average);

        assertThat(points(ScoreComponent.VOLUME, snapshot)).isEqualTo(points);
    }

    @Test
    void volumeExplainsDirectionAndSize() {
        assertThat(explanation(ScoreComponent.VOLUME, today(ScreenField.CHANGE_PERCENT, "-1.20",
                ScreenField.VOLUME, "1800", ScreenField.AVG_VOLUME_20, "1000")))
                .isEqualTo("The close fell 1.20% and volume was 1.80 times its 20-day average.");
    }

    @Test
    void patternsOfTheLastThreeTradingDaysAreRatedByTheirReading() {
        List<LocalDate> days = List.of(FRIDAY, THURSDAY, WEDNESDAY);
        DayValues friday = day(FRIDAY, ScreenField.CLOSE, "100");

        assertThat(rate(ScoreComponent.PATTERN, new StockSnapshot(friday, null, days,
                List.of(new PatternHit(CandlestickPattern.HAMMER, WEDNESDAY)))))
                .isEqualTo(new ComponentScore(ScoreComponent.PATTERN, 100, 10,
                        "Bullish reading: Hammer on 2026-06-10."));
        assertThat(rate(ScoreComponent.PATTERN, new StockSnapshot(friday, null, days,
                List.of(new PatternHit(CandlestickPattern.SHOOTING_STAR, FRIDAY)))).points()).isZero();
        assertThat(rate(ScoreComponent.PATTERN, new StockSnapshot(friday, null, days,
                List.of(new PatternHit(CandlestickPattern.HAMMER, THURSDAY),
                        new PatternHit(CandlestickPattern.EVENING_STAR, FRIDAY)))).points()).isEqualTo(50);
        // A doji has a neutral reading and counts like no pattern at all.
        assertThat(rate(ScoreComponent.PATTERN, new StockSnapshot(friday, null, days,
                List.of(new PatternHit(CandlestickPattern.DOJI, FRIDAY)))))
                .isEqualTo(new ComponentScore(ScoreComponent.PATTERN, 50, 10,
                        "No pattern with a bullish or bearish reading completed in the last 3 trading days."));
        // A pattern four trading days back is outside the window.
        List<LocalDate> fourDays = List.of(FRIDAY, THURSDAY, WEDNESDAY, WEDNESDAY.minusDays(1));
        assertThat(rate(ScoreComponent.PATTERN, new StockSnapshot(friday, null, fourDays,
                List.of(new PatternHit(CandlestickPattern.HAMMER, WEDNESDAY.minusDays(1))))).points()).isEqualTo(50);
    }

    @ParameterizedTest
    // close, volume -> points; the 20 days before ranged from 100 to 120 and average volume is 1000
    @CsvSource({"121, 1000, 100", "121, 999, 80", "120, 5000, 70", "115, 1000, 58", "110, 1000, 45",
            "100, 1000, 20", "99.9, 1000, 0"})
    void breakoutIsRatedByTheCloseAgainstTheRangeOfTheTwentyDaysBefore(String close, String volume, int points) {
        StockSnapshot snapshot = today(ScreenField.CLOSE, close, ScreenField.HIGHEST_HIGH_20, "120",
                ScreenField.LOWEST_LOW_20, "100", ScreenField.VOLUME, volume, ScreenField.AVG_VOLUME_20, "1000");

        assertThat(points(ScoreComponent.BREAKOUT, snapshot)).isEqualTo(points);
    }

    @Test
    void riskRewardMeasuresTheNearestHighAboveAgainstTwiceTheAtr() {
        // Risk is 2 x 5 = 10. The nearest high above the close of 100 is the 50-day high of 115: reward 15.
        StockSnapshot snapshot = today(ScreenField.CLOSE, "100", ScreenField.ATR_14, "5",
                ScreenField.HIGHEST_HIGH_20, "98", ScreenField.HIGHEST_HIGH_50, "115",
                ScreenField.HIGHEST_HIGH_250, "140");

        assertThat(rate(ScoreComponent.RISK_REWARD, snapshot)).isEqualTo(new ComponentScore(
                ScoreComponent.RISK_REWARD, 50, 10, "Reward 15.00 (up to the 50-day high of 115.00) against risk "
                + "10.00 (twice the ATR of 5.00): a ratio of 1.50."));
        assertThat(points(ScoreComponent.RISK_REWARD, today(ScreenField.CLOSE, "100", ScreenField.ATR_14, "5",
                ScreenField.HIGHEST_HIGH_20, "130"))).isEqualTo(100);
        assertThat(points(ScoreComponent.RISK_REWARD, today(ScreenField.CLOSE, "100", ScreenField.ATR_14, "5",
                ScreenField.HIGHEST_HIGH_20, "145"))).isEqualTo(100);
        assertThat(points(ScoreComponent.RISK_REWARD, today(ScreenField.CLOSE, "100", ScreenField.ATR_14, "5",
                ScreenField.HIGHEST_HIGH_20, "101"))).isEqualTo(3);
    }

    @Test
    void riskRewardIsNotRatedWithoutALevelAboveTheClose() {
        ComponentScore atTheTop = rate(ScoreComponent.RISK_REWARD, today(ScreenField.CLOSE, "100",
                ScreenField.ATR_14, "5", ScreenField.HIGHEST_HIGH_20, "98", ScreenField.HIGHEST_HIGH_50, "100"));

        assertThat(atTheTop.rated()).isFalse();
        assertThat(atTheTop.explanation()).isEqualTo("Not rated: the close (100.00) is at or above every stored "
                + "high level, so there is no level above it to measure a reward to.");
        assertThat(rate(ScoreComponent.RISK_REWARD, today(ScreenField.CLOSE, "100", ScreenField.ATR_14, "5"))
                .explanation()).isEqualTo("Not rated: the 20-day high is not available on this day; the stored "
                + "history is too short for it.");
    }

    @Test
    void aComponentWithoutItsDataIsNotRated() {
        for (ScoreComponent component : ScoreComponent.values()) {
            if (component == ScoreComponent.PATTERN) {
                continue;
            }
            ComponentScore rating = rate(component, today(ScreenField.OPEN, "100"));
            assertThat(rating.rated()).as(component.name()).isFalse();
            assertThat(rating.explanation()).as(component.name()).startsWith("Not rated: ");
        }
    }

    // --- the whole score -------------------------------------------------------------------------

    @Test
    void theScoreIsTheWeightedAverageOfThePoints() {
        // RSI 50 -> 50 points (weight 15); MACD above signal and zero -> 85 (15); pattern none -> 50 (10).
        // EMA: 90 (20). Volume: up on 1.2x -> 75 (10). Breakout: close 110 in 100..120 -> 45 (15).
        // Risk/reward: reward 10 against risk 10 -> ratio 1 -> 33 (15).
        StockSnapshot snapshot = today(ScreenField.RSI_14, "50", ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL,
                "0.1", ScreenField.CLOSE, "110", ScreenField.EMA_20, "105", ScreenField.EMA_50, "100",
                ScreenField.CHANGE_PERCENT, "1", ScreenField.VOLUME, "1200", ScreenField.AVG_VOLUME_20, "1000",
                ScreenField.HIGHEST_HIGH_20, "120", ScreenField.LOWEST_LOW_20, "100", ScreenField.ATR_14, "5");

        ScoreResult result = ScoreCalculator.score(ScoringProfile.standard(), snapshot);

        // (50*15 + 85*15 + 90*20 + 75*10 + 50*10 + 45*15 + 33*15) / 100 = 62.45
        assertThat(result.score()).isEqualByComparingTo("62.45");
        assertThat(result.score().scale()).isEqualTo(2);
        assertThat(result.classification()).isEqualTo(Classification.POTENTIAL_CANDIDATE);
        assertThat(result.coveragePercent()).isEqualTo(100);
        assertThat(result.components()).extracting(ComponentScore::component)
                .containsExactly(ScoreComponent.values());
        assertThat(result.components()).extracting(ComponentScore::points)
                .containsExactly(50, 85, 90, 75, 50, 45, 33);
    }

    @Test
    void aComponentThatCannotBeRatedIsLeftOutOfTheAverageNotCountedAsLow() {
        // Only RSI (65 -> 100 points, weight 15), EMA trend (90, weight 20), volume (75, weight 10) and
        // patterns (50, weight 10) can be rated: 55 of 100 weight.
        StockSnapshot snapshot = today(ScreenField.RSI_14, "65", ScreenField.CLOSE, "110", ScreenField.EMA_20,
                "105", ScreenField.EMA_50, "100", ScreenField.CHANGE_PERCENT, "1", ScreenField.VOLUME, "1200",
                ScreenField.AVG_VOLUME_20, "1000");

        ScoreResult result = ScoreCalculator.score(ScoringProfile.standard(), snapshot);

        // (100*15 + 90*20 + 75*10 + 50*10) / 55 = 82.73
        assertThat(result.score()).isEqualByComparingTo("82.73");
        assertThat(result.coveragePercent()).isEqualTo(55);
        assertThat(result.components()).hasSize(7);
        assertThat(result.components()).filteredOn(component -> !component.rated())
                .extracting(ComponentScore::component)
                .containsExactly(ScoreComponent.MACD, ScoreComponent.BREAKOUT, ScoreComponent.RISK_REWARD);
    }

    @Test
    void noScoreIsGivenWhenLessThanHalfTheWeightCanBeRated() {
        // RSI (15), volume (10) and patterns (10) carry 35 of 100.
        StockSnapshot snapshot = today(ScreenField.RSI_14, "65", ScreenField.CHANGE_PERCENT, "1",
                ScreenField.VOLUME, "1200", ScreenField.AVG_VOLUME_20, "1000");

        ScoreResult result = ScoreCalculator.score(ScoringProfile.standard(), snapshot);

        assertThat(result.scored()).isFalse();
        assertThat(result.score()).isNull();
        assertThat(result.classification()).isNull();
        assertThat(result.coveragePercent()).isEqualTo(35);
    }

    @Test
    void aComponentWithNoWeightIsLeftOut() {
        ScoreResult result = ScoreCalculator.score(only(ScoreComponent.RSI), today(ScreenField.RSI_14, "65"));

        assertThat(result.components()).extracting(ComponentScore::component).containsExactly(ScoreComponent.RSI);
        assertThat(result.score()).isEqualByComparingTo("100");
        assertThat(result.coveragePercent()).isEqualTo(100);
    }

    @ParameterizedTest
    @CsvSource({"100, STRONG_CANDIDATE", "75, STRONG_CANDIDATE", "74.99, POTENTIAL_CANDIDATE",
            "60, POTENTIAL_CANDIDATE", "59.99, NEUTRAL", "40, NEUTRAL", "39.99, WEAK_CANDIDATE", "0, WEAK_CANDIDATE"})
    void aClassificationStartsAtItsThreshold(String score, Classification expected) {
        assertThat(ScoringProfile.standard().classify(new BigDecimal(score))).isEqualTo(expected);
    }

    @Test
    void aProfileMustBeComplete() {
        Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoringProfile.standard().weights());
        weights.remove(ScoreComponent.MACD);
        assertThatThrownBy(() -> new ScoringProfile(weights, 75, 60, 40))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("A weight is needed for MACD.");
        weights.put(ScoreComponent.MACD, 101);
        assertThatThrownBy(() -> new ScoringProfile(weights, 75, 60, 40))
                .hasMessage("The weight of MACD must be between 0 and 100.");
        weights.replaceAll((component, weight) -> 0);
        assertThatThrownBy(() -> new ScoringProfile(weights, 75, 60, 40))
                .hasMessage("At least one component needs a weight above 0.");
        Map<ScoreComponent, Integer> standard = ScoringProfile.standard().weights();
        for (int[] thresholds : new int[][] {{60, 60, 40}, {75, 40, 40}, {75, 60, 0}, {101, 60, 40}, {50, 60, 40}}) {
            assertThatThrownBy(() -> new ScoringProfile(standard, thresholds[0], thresholds[1], thresholds[2]))
                    .hasMessage("The thresholds must rise from neutral to potential to strong, between 1 and 100.");
        }
        assertThat(ScoringProfile.standard().totalWeight()).isEqualTo(100);
    }

    // --- helpers ---------------------------------------------------------------------------------

    /** A profile in which one component alone counts. */
    private static ScoringProfile only(ScoreComponent component) {
        Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
        for (ScoreComponent each : ScoreComponent.values()) {
            weights.put(each, each == component ? 10 : 0);
        }
        return new ScoringProfile(weights, 75, 60, 40);
    }

    private static ComponentScore rate(ScoreComponent component, StockSnapshot snapshot) {
        ScoreResult result = ScoreCalculator.score(only(component), snapshot);
        assertThat(result.components()).hasSize(1);
        return result.components().get(0);
    }

    private static Integer points(ScoreComponent component, StockSnapshot snapshot) {
        return rate(component, snapshot).points();
    }

    private static String explanation(ScoreComponent component, StockSnapshot snapshot) {
        return rate(component, snapshot).explanation();
    }

    private static StockSnapshot today(Object... fieldsAndValues) {
        return new StockSnapshot(day(FRIDAY, fieldsAndValues), null, List.of(FRIDAY), List.of());
    }

    private static StockSnapshot snapshot(DayValues current, DayValues previous) {
        return new StockSnapshot(current, previous, List.of(current.date(), previous.date()), List.of());
    }

    /** @param fieldsAndValues a field, its value as text, the next field, its value, ... */
    private static DayValues day(LocalDate date, Object... fieldsAndValues) {
        Map<ScreenField, BigDecimal> values = new EnumMap<>(ScreenField.class);
        for (int i = 0; i < fieldsAndValues.length; i += 2) {
            values.put((ScreenField) fieldsAndValues[i], new BigDecimal(((String) fieldsAndValues[i + 1]).strip()));
        }
        return new DayValues(date, values);
    }
}
