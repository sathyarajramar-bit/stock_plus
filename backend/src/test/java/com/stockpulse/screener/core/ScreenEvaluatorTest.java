package com.stockpulse.screener.core;

import static com.stockpulse.screener.core.ComparisonOperator.CROSSES_ABOVE;
import static com.stockpulse.screener.core.ComparisonOperator.CROSSES_BELOW;
import static com.stockpulse.screener.core.ComparisonOperator.GREATER_OR_EQUAL;
import static com.stockpulse.screener.core.ComparisonOperator.GREATER_THAN;
import static com.stockpulse.screener.core.ComparisonOperator.LESS_OR_EQUAL;
import static com.stockpulse.screener.core.ComparisonOperator.LESS_THAN;
import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScreenEvaluatorTest {

    private static final LocalDate THURSDAY = LocalDate.of(2026, 6, 11);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 6, 12);

    // --- one day ---------------------------------------------------------------------------------

    @Test
    void aFieldBelowANumberIsMetAndQuotesTheFigure() {
        ConditionResult result = single(new Comparison(ScreenField.RSI_14, LESS_THAN, Operand.of("30")),
                snapshot(day(FRIDAY, ScreenField.RSI_14, "27.4123")));

        assertThat(result.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(result.detail()).isEqualTo("RSI (14) 27.41 is below 30.");
    }

    @Test
    void theBoundaryBelongsOnlyToTheOperatorsThatIncludeIt() {
        StockSnapshot atThirty = snapshot(day(FRIDAY, ScreenField.RSI_14, "30.0000"));

        assertThat(single(compare(ScreenField.RSI_14, LESS_THAN, "30"), atThirty))
                .isEqualTo(new ConditionResult(compare(ScreenField.RSI_14, LESS_THAN, "30"),
                        ConditionOutcome.NOT_MET, "RSI (14) 30.00 is not below 30."));
        assertThat(single(compare(ScreenField.RSI_14, GREATER_THAN, "30"), atThirty).detail())
                .isEqualTo("RSI (14) 30.00 is not above 30.");
        assertThat(single(compare(ScreenField.RSI_14, LESS_OR_EQUAL, "30"), atThirty).detail())
                .isEqualTo("RSI (14) 30.00 is at or below 30.");
        assertThat(single(compare(ScreenField.RSI_14, GREATER_OR_EQUAL, "30"), atThirty).outcome())
                .isEqualTo(ConditionOutcome.MET);
        assertThat(single(compare(ScreenField.RSI_14, GREATER_OR_EQUAL, "30.01"), atThirty).detail())
                .isEqualTo("RSI (14) 30.00 is below 30.01.");
        assertThat(single(compare(ScreenField.RSI_14, LESS_OR_EQUAL, "29.99"), atThirty).detail())
                .isEqualTo("RSI (14) 30.00 is above 29.99.");
    }

    @Test
    void aFieldIsComparedWithAnotherFieldOfTheSameDay() {
        Comparison emaAbove = new Comparison(ScreenField.EMA_20, GREATER_THAN, Operand.of(ScreenField.EMA_50));

        ConditionResult met = single(emaAbove,
                snapshot(day(FRIDAY, ScreenField.EMA_20, "1512.3", ScreenField.EMA_50, "1498.1")));
        ConditionResult notMet = single(emaAbove,
                snapshot(day(FRIDAY, ScreenField.EMA_20, "1490", ScreenField.EMA_50, "1498.1")));

        assertThat(met.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(met.detail()).isEqualTo("EMA (20) 1512.30 is above EMA (50) 1498.10.");
        assertThat(notMet.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
        assertThat(notMet.detail()).isEqualTo("EMA (20) 1490.00 is not above EMA (50) 1498.10.");
    }

    @Test
    void aMultiplierScalesTheOtherFieldAndTheDetailShowsTheArithmetic() {
        Comparison busy = new Comparison(ScreenField.VOLUME, GREATER_THAN,
                Operand.of(ScreenField.AVG_VOLUME_20, "1.5"));

        ConditionResult met = single(busy,
                snapshot(day(FRIDAY, ScreenField.VOLUME, "1250000", ScreenField.AVG_VOLUME_20, "700000.0000")));
        ConditionResult notMet = single(busy,
                snapshot(day(FRIDAY, ScreenField.VOLUME, "1050000", ScreenField.AVG_VOLUME_20, "700000.0000")));

        assertThat(met.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(met.detail())
                .isEqualTo("Volume 1250000 is above 1.5 × Average volume (20) 700000 = 1050000.");
        // Exactly 1.5 times the average is not above it.
        assertThat(notMet.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
    }

    @Test
    void aValueTheHistoryIsTooShortForMakesTheConditionUncheckable() {
        Comparison aboveLongAverage = new Comparison(ScreenField.CLOSE, GREATER_THAN, Operand.of(ScreenField.SMA_200));

        Evaluation evaluation = ScreenEvaluator.evaluate(ConditionGroup.all(aboveLongAverage),
                snapshot(day(FRIDAY, ScreenField.CLOSE, "1500")));

        assertThat(evaluation.matched()).isFalse();
        assertThat(evaluation.missingData()).isTrue();
        assertThat(evaluation.conditions()).containsExactly(new ConditionResult(aboveLongAverage,
                ConditionOutcome.NO_DATA,
                "SMA (200) is not available on 2026-06-12; the stored history is too short for it."));
        assertThat(evaluation.metDetails()).isEmpty();
    }

    // --- crosses ---------------------------------------------------------------------------------

    @Test
    void aCrossAboveNeedsTheOtherSideOfTheLineOnThePreviousDay() {
        Comparison cross = new Comparison(ScreenField.MACD, CROSSES_ABOVE, Operand.of(ScreenField.MACD_SIGNAL));
        DayValues before = day(THURSDAY, ScreenField.MACD, "-0.5", ScreenField.MACD_SIGNAL, "-0.2");
        DayValues today = day(FRIDAY, ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL, "0.1");

        ConditionResult result = single(cross, snapshot(today, before));

        assertThat(result.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(result.detail()).isEqualTo("MACD line crossed above MACD signal line: -0.50 against -0.20 on "
                + "2026-06-11, 0.30 against 0.10 on 2026-06-12.");
    }

    @Test
    void touchingTheLineTheDayBeforeCountsAsNotYetCrossed() {
        Comparison cross = new Comparison(ScreenField.MACD, CROSSES_ABOVE, Operand.of(ScreenField.MACD_SIGNAL));
        DayValues touching = day(THURSDAY, ScreenField.MACD, "0.1", ScreenField.MACD_SIGNAL, "0.1");
        DayValues above = day(FRIDAY, ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL, "0.1");

        assertThat(single(cross, snapshot(above, touching)).outcome()).isEqualTo(ConditionOutcome.MET);
        // Reaching the line without passing it is not a cross.
        DayValues below = day(THURSDAY, ScreenField.MACD, "0", ScreenField.MACD_SIGNAL, "0.1");
        DayValues reached = day(FRIDAY, ScreenField.MACD, "0.1", ScreenField.MACD_SIGNAL, "0.1");
        assertThat(single(cross, snapshot(reached, below)).outcome()).isEqualTo(ConditionOutcome.NOT_MET);
    }

    @Test
    void stayingAboveIsNotACross() {
        Comparison cross = new Comparison(ScreenField.MACD, CROSSES_ABOVE, Operand.of(ScreenField.MACD_SIGNAL));
        DayValues before = day(THURSDAY, ScreenField.MACD, "0.2", ScreenField.MACD_SIGNAL, "0.1");
        DayValues today = day(FRIDAY, ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL, "0.1");

        ConditionResult result = single(cross, snapshot(today, before));

        assertThat(result.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
        assertThat(result.detail()).isEqualTo("MACD line did not cross above MACD signal line: 0.20 against 0.10 "
                + "on 2026-06-11, 0.30 against 0.10 on 2026-06-12.");
    }

    @Test
    void aCrossBelowIsTheMirrorImage() {
        Comparison cross = new Comparison(ScreenField.CLOSE, CROSSES_BELOW, Operand.of(ScreenField.LOWEST_LOW_20));
        DayValues before = day(THURSDAY, ScreenField.CLOSE, "410", ScreenField.LOWEST_LOW_20, "400");
        DayValues today = day(FRIDAY, ScreenField.CLOSE, "395.5", ScreenField.LOWEST_LOW_20, "400");

        ConditionResult result = single(cross, snapshot(today, before));

        assertThat(result.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(result.detail()).isEqualTo("Close crossed below 20-day low: 410.00 against 400.00 on 2026-06-11, "
                + "395.50 against 400.00 on 2026-06-12.");
        assertThat(single(cross, snapshot(before.values(), today.values())).outcome())
                .isEqualTo(ConditionOutcome.NOT_MET);
    }

    @Test
    void aFieldCanCrossAFixedNumber() {
        Comparison cross = compare(ScreenField.RSI_14, CROSSES_ABOVE, "30");

        ConditionResult result = single(cross, snapshot(day(FRIDAY, ScreenField.RSI_14, "31"),
                day(THURSDAY, ScreenField.RSI_14, "28")));

        assertThat(result.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(result.detail()).isEqualTo("RSI (14) crossed above 30: 28.00 against 30.00 on 2026-06-11, "
                + "31.00 against 30.00 on 2026-06-12.");
    }

    @Test
    void aCrossCannotBeCheckedWithoutThePreviousDayOrItsValues() {
        Comparison cross = new Comparison(ScreenField.MACD, CROSSES_ABOVE, Operand.of(ScreenField.MACD_SIGNAL));
        DayValues today = day(FRIDAY, ScreenField.MACD, "0.3", ScreenField.MACD_SIGNAL, "0.1");

        ConditionResult firstDay = single(cross, snapshot(today));
        ConditionResult noSignalYet = single(cross, snapshot(today, day(THURSDAY, ScreenField.MACD, "-0.5")));

        assertThat(firstDay.outcome()).isEqualTo(ConditionOutcome.NO_DATA);
        assertThat(firstDay.detail()).isEqualTo("MACD line crossed above MACD signal line cannot be checked: "
                + "no trading day before 2026-06-12 is stored.");
        assertThat(noSignalYet.outcome()).isEqualTo(ConditionOutcome.NO_DATA);
        assertThat(noSignalYet.detail()).isEqualTo("MACD signal line is not available on 2026-06-11; the stored "
                + "history is too short for it.");
    }

    // --- groups ----------------------------------------------------------------------------------

    @Test
    void allNeedsEveryMemberAndAnyNeedsOne() {
        Comparison met = compare(ScreenField.RSI_14, LESS_THAN, "30");
        Comparison notMet = compare(ScreenField.CLOSE, GREATER_THAN, "2000");
        StockSnapshot snapshot = snapshot(day(FRIDAY, ScreenField.RSI_14, "25", ScreenField.CLOSE, "1500"));

        assertThat(ScreenEvaluator.evaluate(ConditionGroup.all(met, notMet), snapshot).matched()).isFalse();
        assertThat(ScreenEvaluator.evaluate(ConditionGroup.any(met, notMet), snapshot).matched()).isTrue();
        assertThat(ScreenEvaluator.evaluate(ConditionGroup.all(met), snapshot).matched()).isTrue();
        assertThat(ScreenEvaluator.evaluate(ConditionGroup.any(notMet), snapshot).matched()).isFalse();
    }

    @Test
    void groupsNestAndEveryConditionIsReportedInTheOrderWritten() {
        Comparison trend = new Comparison(ScreenField.EMA_20, GREATER_THAN, Operand.of(ScreenField.EMA_50));
        Comparison lowRsi = compare(ScreenField.RSI_14, LESS_THAN, "45");
        Comparison busy = new Comparison(ScreenField.VOLUME, GREATER_THAN, Operand.of(ScreenField.AVG_VOLUME_20));
        ConditionGroup screen = ConditionGroup.all(trend, ConditionGroup.any(lowRsi, busy));
        StockSnapshot snapshot = snapshot(day(FRIDAY, ScreenField.EMA_20, "110", ScreenField.EMA_50, "100",
                ScreenField.RSI_14, "60", ScreenField.VOLUME, "900", ScreenField.AVG_VOLUME_20, "500"));

        Evaluation evaluation = ScreenEvaluator.evaluate(screen, snapshot);

        assertThat(evaluation.matched()).isTrue();
        assertThat(evaluation.conditions()).extracting(ConditionResult::condition, ConditionResult::outcome)
                .containsExactly(
                        org.assertj.core.api.Assertions.tuple(trend, ConditionOutcome.MET),
                        org.assertj.core.api.Assertions.tuple(lowRsi, ConditionOutcome.NOT_MET),
                        org.assertj.core.api.Assertions.tuple(busy, ConditionOutcome.MET));
        assertThat(evaluation.metDetails()).containsExactly("EMA (20) 110.00 is above EMA (50) 100.00.",
                "Volume 900 is above Average volume (20) 500.");
        assertThat(evaluation.missingData()).isFalse();

        // With the trend condition failing, the inner group no longer helps.
        StockSnapshot falling = snapshot(day(FRIDAY, ScreenField.EMA_20, "90", ScreenField.EMA_50, "100",
                ScreenField.RSI_14, "20", ScreenField.VOLUME, "900", ScreenField.AVG_VOLUME_20, "500"));
        assertThat(ScreenEvaluator.evaluate(screen, falling).matched()).isFalse();
    }

    @Test
    void anUncheckableConditionCountsAsNotMetButIsStillReported() {
        Comparison needsHistory = new Comparison(ScreenField.CLOSE, GREATER_THAN, Operand.of(ScreenField.SMA_200));
        Comparison lowRsi = compare(ScreenField.RSI_14, LESS_THAN, "30");
        StockSnapshot snapshot = snapshot(day(FRIDAY, ScreenField.CLOSE, "1500", ScreenField.RSI_14, "25"));

        Evaluation any = ScreenEvaluator.evaluate(ConditionGroup.any(needsHistory, lowRsi), snapshot);
        Evaluation all = ScreenEvaluator.evaluate(ConditionGroup.all(needsHistory, lowRsi), snapshot);

        assertThat(any.matched()).isTrue();
        assertThat(any.missingData()).isTrue();
        assertThat(all.matched()).isFalse();
        assertThat(all.missingData()).isTrue();
        assertThat(all.conditions()).hasSize(2);
    }

    // --- patterns --------------------------------------------------------------------------------

    @Test
    void aPatternConditionLooksBackOverTradingDays() {
        // Monday back to the Thursday before: the weekend is no trading day.
        List<LocalDate> days = List.of(LocalDate.of(2026, 6, 15), FRIDAY, THURSDAY, LocalDate.of(2026, 6, 10));
        StockSnapshot snapshot = new StockSnapshot(day(days.get(0), ScreenField.CLOSE, "100"), null, days,
                List.of(new PatternHit(CandlestickPattern.HAMMER, THURSDAY)));

        ConditionResult withinThree = single(PatternSeen.of(CandlestickPattern.HAMMER, 3), snapshot);
        ConditionResult withinTwo = single(PatternSeen.of(CandlestickPattern.HAMMER, 2), snapshot);
        ConditionResult onTheDay = single(PatternSeen.of(CandlestickPattern.HAMMER, 1), snapshot);

        assertThat(withinThree.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(withinThree.detail()).isEqualTo("Hammer completed on 2026-06-11.");
        assertThat(withinTwo.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
        assertThat(withinTwo.detail()).isEqualTo("No Hammer completed within the last 2 trading days.");
        assertThat(onTheDay.detail()).isEqualTo("No Hammer completed on the day.");
    }

    @Test
    void aPatternConditionCanAskForAReadingInsteadOfOnePattern() {
        List<LocalDate> days = List.of(FRIDAY, THURSDAY);
        StockSnapshot snapshot = new StockSnapshot(day(FRIDAY, ScreenField.CLOSE, "100"), null, days, List.of(
                new PatternHit(CandlestickPattern.MORNING_STAR, FRIDAY),
                new PatternHit(CandlestickPattern.DOJI, FRIDAY),
                new PatternHit(CandlestickPattern.HAMMER, THURSDAY)));

        ConditionResult bullish = single(PatternSeen.withReading(PatternDirection.BULLISH, 2), snapshot);
        ConditionResult bearish = single(PatternSeen.withReading(PatternDirection.BEARISH, 2), snapshot);
        ConditionResult otherPattern = single(PatternSeen.of(CandlestickPattern.SHOOTING_STAR, 2), snapshot);

        assertThat(bullish.outcome()).isEqualTo(ConditionOutcome.MET);
        assertThat(bullish.detail())
                .isEqualTo("Morning Star completed on 2026-06-12, Hammer completed on 2026-06-11.");
        assertThat(bearish.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
        assertThat(bearish.detail())
                .isEqualTo("No pattern with a bearish reading completed within the last 2 trading days.");
        assertThat(otherPattern.outcome()).isEqualTo(ConditionOutcome.NOT_MET);
    }

    @Test
    void aWindowLongerThanTheStoredHistoryUsesWhatThereIs() {
        StockSnapshot snapshot = new StockSnapshot(day(FRIDAY, ScreenField.CLOSE, "100"), null,
                List.of(FRIDAY, THURSDAY), List.of(new PatternHit(CandlestickPattern.DOJI, THURSDAY)));

        assertThat(single(PatternSeen.of(CandlestickPattern.DOJI, 10), snapshot).outcome())
                .isEqualTo(ConditionOutcome.MET);
    }

    // --- helpers ---------------------------------------------------------------------------------

    private static ConditionResult single(ScreenCondition condition, StockSnapshot snapshot) {
        Evaluation evaluation = ScreenEvaluator.evaluate(ConditionGroup.all(condition), snapshot);
        assertThat(evaluation.conditions()).hasSize(1);
        assertThat(evaluation.matched()).isEqualTo(evaluation.conditions().get(0).outcome() == ConditionOutcome.MET);
        return evaluation.conditions().get(0);
    }

    private static Comparison compare(ScreenField field, ComparisonOperator operator, String value) {
        return new Comparison(field, operator, Operand.of(value));
    }

    private static StockSnapshot snapshot(DayValues current) {
        return new StockSnapshot(current, null, List.of(current.date()), List.of());
    }

    private static StockSnapshot snapshot(DayValues current, DayValues previous) {
        return new StockSnapshot(current, previous, List.of(current.date(), previous.date()), List.of());
    }

    /** The values of {@code current} on Friday and of {@code previous} on Thursday. */
    private static StockSnapshot snapshot(Map<ScreenField, BigDecimal> current, Map<ScreenField, BigDecimal> previous) {
        return snapshot(new DayValues(FRIDAY, current), new DayValues(THURSDAY, previous));
    }

    /** @param fieldsAndValues a field, its value as text, the next field, its value, ... */
    private static DayValues day(LocalDate date, Object... fieldsAndValues) {
        Map<ScreenField, BigDecimal> values = new EnumMap<>(ScreenField.class);
        for (int i = 0; i < fieldsAndValues.length; i += 2) {
            values.put((ScreenField) fieldsAndValues[i], new BigDecimal((String) fieldsAndValues[i + 1]));
        }
        return new DayValues(date, values);
    }
}
