package com.stockpulse.screener.core;

import static com.stockpulse.screener.core.ComparisonOperator.GREATER_THAN;
import static com.stockpulse.screener.core.ComparisonOperator.LESS_THAN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScreenRulesTest {

    private static final Comparison LOW_RSI = new Comparison(ScreenField.RSI_14, LESS_THAN, Operand.of("30"));
    private static final Comparison BUSY = new Comparison(ScreenField.VOLUME, GREATER_THAN,
            Operand.of(ScreenField.AVG_VOLUME_20, "1.5"));
    private static final PatternSeen HAMMER = PatternSeen.of(CandlestickPattern.HAMMER, 3);

    @Test
    void aScreenWithinTheLimitsIsAccepted() {
        assertThatCode(() -> ScreenRules.validate(ConditionGroup.all(LOW_RSI, ConditionGroup.any(BUSY, HAMMER))))
                .doesNotThrowAnyException();
        // Fields without a natural lower bound may be compared with negative numbers.
        assertThatCode(() -> ScreenRules.validate(ConditionGroup.all(
                new Comparison(ScreenField.MACD_HISTOGRAM, LESS_THAN, Operand.of("-1.5")),
                new Comparison(ScreenField.CHANGE_PERCENT, LESS_THAN, Operand.of("-3")))))
                .doesNotThrowAnyException();
    }

    @Test
    void theNumberOfConditionsIsLimitedOverAllGroups() {
        List<ScreenNode> ten = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(LOW_RSI);
        }
        ConditionGroup twenty = ConditionGroup.all(new ConditionGroup(GroupMatch.ALL, ten),
                new ConditionGroup(GroupMatch.ANY, ten));
        ConditionGroup twentyOne = ConditionGroup.all(new ConditionGroup(GroupMatch.ALL, ten),
                new ConditionGroup(GroupMatch.ANY, ten), BUSY);

        assertThatCode(() -> ScreenRules.validate(twenty)).doesNotThrowAnyException();
        assertInvalid(twentyOne, "A screen can have at most 20 conditions.");
    }

    @Test
    void groupsNestTwoLevelsAndNoDeeper() {
        ConditionGroup threeLevels = ConditionGroup.all(ConditionGroup.any(ConditionGroup.all(LOW_RSI)));

        assertInvalid(threeLevels, "Groups can be nested at most 2 levels deep.");
        assertInvalid(null, "A screen needs at least one condition.");
    }

    @Test
    void fieldsOfDifferentKindsCannotBeCompared() {
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.CLOSE, GREATER_THAN,
                        Operand.of(ScreenField.RSI_14))),
                "Close cannot be compared with RSI (14): they measure different things.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.VOLUME, GREATER_THAN,
                        Operand.of(ScreenField.CLOSE))),
                "Volume cannot be compared with Close: they measure different things.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.CLOSE, GREATER_THAN,
                Operand.of(ScreenField.CLOSE))), "Close cannot be compared with itself.");
    }

    @Test
    void numbersMustSuitTheField() {
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.RSI_14, LESS_THAN, Operand.of("130"))),
                "RSI (14) lies between 0 and 100; compare it with a number in that range.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.CLOSE, LESS_THAN, Operand.of("-1"))),
                "Close is never negative; compare it with a number of 0 or more.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.CLOSE, LESS_THAN, Operand.of("1e13"))),
                "The number compared with Close is out of range.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.VOLUME, GREATER_THAN,
                        Operand.of(ScreenField.AVG_VOLUME_20, "0"))),
                "A multiplier must be above 0 and at most 100.");
        assertInvalid(ConditionGroup.all(new Comparison(ScreenField.VOLUME, GREATER_THAN,
                        Operand.of(ScreenField.AVG_VOLUME_20, "100.5"))),
                "A multiplier must be above 0 and at most 100.");
    }

    @Test
    void aPatternConditionLooksBackOneToTwentyDays() {
        assertThatCode(() -> ScreenRules.validate(ConditionGroup.all(PatternSeen.of(CandlestickPattern.DOJI, 1),
                PatternSeen.withReading(PatternDirection.BEARISH, 20)))).doesNotThrowAnyException();
        assertInvalid(ConditionGroup.all(PatternSeen.of(CandlestickPattern.DOJI, 0)),
                "A pattern condition can look back between 1 and 20 trading days.");
        assertInvalid(ConditionGroup.all(PatternSeen.of(CandlestickPattern.DOJI, 21)),
                "A pattern condition can look back between 1 and 20 trading days.");
    }

    @Test
    void incompletePartsAreRefusedWhenTheyAreBuilt() {
        assertThatThrownBy(() -> new ConditionGroup(GroupMatch.ALL, List.of()))
                .isInstanceOf(InvalidScreenException.class).hasMessage("A group needs at least one condition.");
        assertThatThrownBy(() -> new ConditionGroup(null, List.of(LOW_RSI)))
                .isInstanceOf(InvalidScreenException.class);
        assertThatThrownBy(() -> new Operand(null, null, null)).isInstanceOf(InvalidScreenException.class)
                .hasMessage("A comparison needs either a number or a field to compare with.");
        assertThatThrownBy(() -> new Operand(java.math.BigDecimal.ONE, ScreenField.CLOSE, null))
                .isInstanceOf(InvalidScreenException.class);
        assertThatThrownBy(() -> new Comparison(null, LESS_THAN, Operand.of("1")))
                .isInstanceOf(InvalidScreenException.class);
        assertThatThrownBy(() -> new PatternSeen(null, null, 3)).isInstanceOf(InvalidScreenException.class)
                .hasMessage("A pattern condition needs either a pattern or a reading.");
        assertThatThrownBy(() -> new PatternSeen(CandlestickPattern.DOJI, PatternDirection.NEUTRAL, 3))
                .isInstanceOf(InvalidScreenException.class);
    }

    @Test
    void aScreenIsDescribedInWords() {
        assertThat(ScreenRules.describe(ConditionGroup.all(LOW_RSI))).isEqualTo("RSI (14) is below 30");
        assertThat(ScreenRules.describe(ConditionGroup.all(LOW_RSI, ConditionGroup.any(BUSY, HAMMER))))
                .isEqualTo("All of: RSI (14) is below 30; (any of: Volume is above 1.5 × Average volume (20); "
                        + "Hammer completed within the last 3 trading days)");
        assertThat(ScreenRules.describe(ConditionGroup.any(
                new Comparison(ScreenField.MACD, ComparisonOperator.CROSSES_ABOVE, Operand.of(ScreenField.MACD_SIGNAL)),
                PatternSeen.withReading(PatternDirection.BULLISH, 1))))
                .isEqualTo("Any of: MACD line crossed above MACD signal line; A pattern with a bullish reading "
                        + "completed on the day");
    }

    @Test
    void conditionsAreListedInTheOrderWritten() {
        assertThat(ScreenRules.conditions(ConditionGroup.all(LOW_RSI, ConditionGroup.any(BUSY, HAMMER))))
                .containsExactly(LOW_RSI, BUSY, HAMMER);
    }

    private static void assertInvalid(ConditionGroup screen, String message) {
        assertThatThrownBy(() -> ScreenRules.validate(screen))
                .isInstanceOf(InvalidScreenException.class).hasMessage(message);
    }
}
