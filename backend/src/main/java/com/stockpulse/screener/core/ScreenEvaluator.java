package com.stockpulse.screener.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks a screen against the snapshot of one stock.
 *
 * <p>Three rules hold throughout:
 * <ul>
 *   <li>Only the snapshot is read, and a snapshot ends on the screened day, so a result never
 *       depends on anything that happened later.</li>
 *   <li>A condition whose data is missing is not met. It is reported as {@code NO_DATA}, not
 *       as a plain miss, so the caller can tell "does not qualify" from "cannot be checked".</li>
 *   <li>Every condition is checked, also when the result of its group is already decided, so
 *       that the findings of a stock are complete.</li>
 * </ul>
 */
public final class ScreenEvaluator {

    private ScreenEvaluator() {
    }

    public static Evaluation evaluate(ConditionGroup root, StockSnapshot snapshot) {
        List<ConditionResult> results = new ArrayList<>();
        boolean matched = evaluate(root, snapshot, results);
        return new Evaluation(matched, results);
    }

    private static boolean evaluate(ConditionGroup group, StockSnapshot snapshot, List<ConditionResult> results) {
        boolean all = true;
        boolean any = false;
        for (ScreenNode child : group.children()) {
            boolean met = switch (child) {
                case ConditionGroup nested -> evaluate(nested, snapshot, results);
                case ScreenCondition condition -> {
                    ConditionResult result = check(condition, snapshot);
                    results.add(result);
                    yield result.outcome() == ConditionOutcome.MET;
                }
            };
            all &= met;
            any |= met;
        }
        return group.match() == GroupMatch.ALL ? all : any;
    }

    private static ConditionResult check(ScreenCondition condition, StockSnapshot snapshot) {
        return switch (condition) {
            case Comparison comparison -> comparison.operator().isCross()
                    ? checkCross(comparison, snapshot)
                    : checkLevel(comparison, snapshot);
            case PatternSeen pattern -> checkPattern(pattern, snapshot);
        };
    }

    // --- one day ---------------------------------------------------------------------------------

    private static ConditionResult checkLevel(Comparison comparison, StockSnapshot snapshot) {
        Sides sides = sides(comparison, snapshot.current());
        if (sides.missing() != null) {
            return noData(comparison, sides.missing().label() + " is not available on " + snapshot.current().date()
                    + "; the stored history is too short for it.");
        }
        boolean met = holds(comparison.operator(), sides);
        String phrase = met ? comparison.operator().phrase() : negated(comparison.operator());
        String detail = comparison.field().label() + " " + format(sides.left(), comparison.field()) + " " + phrase
                + " " + rightText(comparison, sides) + ".";
        return new ConditionResult(comparison, met ? ConditionOutcome.MET : ConditionOutcome.NOT_MET, detail);
    }

    private static boolean holds(ComparisonOperator operator, Sides sides) {
        int order = sides.left().compareTo(sides.right());
        return switch (operator) {
            case GREATER_THAN -> order > 0;
            case GREATER_OR_EQUAL -> order >= 0;
            case LESS_THAN -> order < 0;
            case LESS_OR_EQUAL -> order <= 0;
            case CROSSES_ABOVE, CROSSES_BELOW ->
                    throw new IllegalArgumentException("A cross needs two days: " + operator);
        };
    }

    private static String negated(ComparisonOperator operator) {
        return switch (operator) {
            case GREATER_THAN -> "is not above";
            case GREATER_OR_EQUAL -> "is below";
            case LESS_THAN -> "is not below";
            case LESS_OR_EQUAL -> "is above";
            case CROSSES_ABOVE -> "did not cross above";
            case CROSSES_BELOW -> "did not cross below";
        };
    }

    // --- two days --------------------------------------------------------------------------------

    /**
     * A cross above: at or below the other side on the previous trading day, above it on the
     * screened day. "At" counts as not yet crossed, so a line that only touches the other and
     * then rises is reported once, on the day it rises.
     */
    private static ConditionResult checkCross(Comparison comparison, StockSnapshot snapshot) {
        if (snapshot.previous() == null) {
            return noData(comparison, comparison.describe() + " cannot be checked: no trading day before "
                    + snapshot.current().date() + " is stored.");
        }
        Sides today = sides(comparison, snapshot.current());
        Sides before = sides(comparison, snapshot.previous());
        if (today.missing() != null || before.missing() != null) {
            ScreenField missing = today.missing() != null ? today.missing() : before.missing();
            LocalDate day = today.missing() != null ? snapshot.current().date() : snapshot.previous().date();
            return noData(comparison, missing.label() + " is not available on " + day
                    + "; the stored history is too short for it.");
        }
        int orderBefore = before.left().compareTo(before.right());
        int orderToday = today.left().compareTo(today.right());
        boolean met = comparison.operator() == ComparisonOperator.CROSSES_ABOVE
                ? orderBefore <= 0 && orderToday > 0
                : orderBefore >= 0 && orderToday < 0;
        String phrase = met ? comparison.operator().phrase() : negated(comparison.operator());
        String detail = comparison.field().label() + " " + phrase + " " + comparison.operand().describe() + ": "
                + pair(comparison, before) + " on " + snapshot.previous().date() + ", "
                + pair(comparison, today) + " on " + snapshot.current().date() + ".";
        return new ConditionResult(comparison, met ? ConditionOutcome.MET : ConditionOutcome.NOT_MET, detail);
    }

    /** "1480.10 against 1498.00": both sides of a cross on one day. */
    private static String pair(Comparison comparison, Sides sides) {
        return format(sides.left(), comparison.field()) + " against " + format(sides.right(), rightField(comparison));
    }

    // --- patterns --------------------------------------------------------------------------------

    private static ConditionResult checkPattern(PatternSeen condition, StockSnapshot snapshot) {
        List<LocalDate> days = snapshot.recentDates();
        // Trading days, not calendar days: the window reaches back over weekends and holidays.
        LocalDate earliest = days.get(Math.min(condition.withinDays(), days.size()) - 1);
        List<String> found = new ArrayList<>();
        for (PatternHit hit : snapshot.patterns()) {
            if (condition.accepts(hit.pattern()) && !hit.date().isBefore(earliest)
                    && !hit.date().isAfter(snapshot.current().date())) {
                found.add(hit.pattern().displayName() + " completed on " + hit.date());
            }
        }
        if (found.isEmpty()) {
            return new ConditionResult(condition, ConditionOutcome.NOT_MET,
                    "No " + condition.subject() + " completed " + condition.period() + ".");
        }
        return new ConditionResult(condition, ConditionOutcome.MET, String.join(", ", found) + ".");
    }

    // --- shared ----------------------------------------------------------------------------------

    /**
     * Both sides of a comparison on one day.
     *
     * @param missing the first field that has no value on the day; null when both sides are known
     */
    private record Sides(BigDecimal left, BigDecimal right, BigDecimal rightBase, ScreenField missing) {
    }

    private static Sides sides(Comparison comparison, DayValues day) {
        BigDecimal left = day.get(comparison.field());
        if (left == null) {
            return new Sides(null, null, null, comparison.field());
        }
        Operand operand = comparison.operand();
        if (!operand.isField()) {
            return new Sides(left, operand.value(), null, null);
        }
        BigDecimal base = day.get(operand.field());
        if (base == null) {
            return new Sides(left, null, null, operand.field());
        }
        return new Sides(left, base.multiply(operand.multiplier()), base, null);
    }

    /** The right side with its figure: "30", "EMA (50) 1498.10" or "1.5 × Average volume (20) 700000 = 1050000". */
    private static String rightText(Comparison comparison, Sides sides) {
        Operand operand = comparison.operand();
        if (!operand.isField()) {
            return operand.describe();
        }
        if (operand.isPlainField()) {
            return operand.describe() + " " + format(sides.right(), operand.field());
        }
        return operand.describe() + " " + format(sides.rightBase(), operand.field()) + " = "
                + format(sides.right(), operand.field());
    }

    /** The field whose number format the right side of a comparison uses. */
    private static ScreenField rightField(Comparison comparison) {
        return comparison.operand().isField() ? comparison.operand().field() : comparison.field();
    }

    private static String format(BigDecimal value, ScreenField field) {
        return value.setScale(field.decimals(), RoundingMode.HALF_UP).toPlainString();
    }

    private static ConditionResult noData(ScreenCondition condition, String detail) {
        return new ConditionResult(condition, ConditionOutcome.NO_DATA, detail);
    }
}
