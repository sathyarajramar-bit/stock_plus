package com.stockpulse.screener.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * The limits every screen must keep, and the walk over a screen's tree that
 * the other classes share.
 */
public final class ScreenRules {

    /** Conditions in one screen, over all groups. */
    public static final int MAX_CONDITIONS = 20;
    /** Levels of groups: 2 allows "A and (B or C)". */
    public static final int MAX_GROUP_DEPTH = 2;
    /** How far back a pattern condition may look, in trading days. */
    public static final int MAX_PATTERN_DAYS = 20;
    public static final BigDecimal MAX_MULTIPLIER = BigDecimal.valueOf(100);
    /** Largest fixed number a field may be compared with, in either direction. */
    public static final BigDecimal MAX_VALUE = new BigDecimal("1000000000000");

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private ScreenRules() {
    }

    /** @throws InvalidScreenException naming the first rule the screen breaks */
    public static void validate(ConditionGroup root) {
        if (root == null) {
            throw new InvalidScreenException("A screen needs at least one condition.");
        }
        checkDepth(root, 1);
        List<ScreenCondition> conditions = conditions(root);
        if (conditions.size() > MAX_CONDITIONS) {
            throw new InvalidScreenException("A screen can have at most " + MAX_CONDITIONS + " conditions.");
        }
        for (ScreenCondition condition : conditions) {
            switch (condition) {
                case Comparison comparison -> validate(comparison);
                case PatternSeen pattern -> validate(pattern);
            }
        }
    }

    /** All conditions of a screen, in the order they are written. */
    public static List<ScreenCondition> conditions(ConditionGroup root) {
        List<ScreenCondition> found = new ArrayList<>();
        collect(root, found);
        return List.copyOf(found);
    }

    /** The whole screen in one sentence, for example "All of: RSI (14) is below 30; Volume is above ...". */
    public static String describe(ConditionGroup root) {
        return describe(root, true);
    }

    private static String describe(ConditionGroup group, boolean top) {
        List<String> parts = new ArrayList<>();
        for (ScreenNode child : group.children()) {
            parts.add(switch (child) {
                case ConditionGroup nested -> describe(nested, false);
                case ScreenCondition condition -> condition.describe();
            });
        }
        if (parts.size() == 1) {
            return parts.get(0);
        }
        String text = (group.match() == GroupMatch.ALL ? "all of: " : "any of: ") + String.join("; ", parts);
        return top ? Character.toUpperCase(text.charAt(0)) + text.substring(1) : "(" + text + ")";
    }

    private static void collect(ConditionGroup group, List<ScreenCondition> found) {
        for (ScreenNode child : group.children()) {
            switch (child) {
                case ConditionGroup nested -> collect(nested, found);
                case ScreenCondition condition -> found.add(condition);
            }
        }
    }

    private static void checkDepth(ConditionGroup group, int depth) {
        if (depth > MAX_GROUP_DEPTH) {
            throw new InvalidScreenException("Groups can be nested at most " + MAX_GROUP_DEPTH + " levels deep.");
        }
        for (ScreenNode child : group.children()) {
            if (child instanceof ConditionGroup nested) {
                checkDepth(nested, depth + 1);
            }
        }
    }

    private static void validate(Comparison comparison) {
        ScreenField field = comparison.field();
        Operand operand = comparison.operand();
        if (operand.isField()) {
            if (operand.field().family() != field.family()) {
                throw new InvalidScreenException(field.label() + " cannot be compared with "
                        + operand.field().label() + ": they measure different things.");
            }
            if (operand.field() == field && operand.isPlainField()) {
                throw new InvalidScreenException(field.label() + " cannot be compared with itself.");
            }
            if (operand.multiplier().signum() <= 0 || operand.multiplier().compareTo(MAX_MULTIPLIER) > 0) {
                throw new InvalidScreenException("A multiplier must be above 0 and at most "
                        + MAX_MULTIPLIER.toPlainString() + ".");
            }
            return;
        }
        BigDecimal value = operand.value();
        if (value.abs().compareTo(MAX_VALUE) > 0) {
            throw new InvalidScreenException("The number compared with " + field.label() + " is out of range.");
        }
        if (field.family() == FieldFamily.OSCILLATOR && (value.signum() < 0 || value.compareTo(HUNDRED) > 0)) {
            throw new InvalidScreenException(field.label() + " lies between 0 and 100; compare it with a number "
                    + "in that range.");
        }
        if ((field.family() == FieldFamily.PRICE || field.family() == FieldFamily.VOLUME
                || field.family() == FieldFamily.RANGE) && value.signum() < 0) {
            throw new InvalidScreenException(field.label() + " is never negative; compare it with a number of "
                    + "0 or more.");
        }
    }

    private static void validate(PatternSeen pattern) {
        if (pattern.withinDays() < 1 || pattern.withinDays() > MAX_PATTERN_DAYS) {
            throw new InvalidScreenException("A pattern condition can look back between 1 and " + MAX_PATTERN_DAYS
                    + " trading days.");
        }
    }
}
