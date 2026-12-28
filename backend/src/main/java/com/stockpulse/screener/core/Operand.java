package com.stockpulse.screener.core;

import java.math.BigDecimal;

/**
 * The right side of a comparison: a fixed number, or another field of the same
 * day, optionally multiplied ("1.5 times the average volume").
 *
 * @param value      the fixed number; null when the operand is a field
 * @param field      the field; null when the operand is a fixed number
 * @param multiplier factor applied to the field's value; 1 for the plain field
 */
public record Operand(BigDecimal value, ScreenField field, BigDecimal multiplier) {

    public Operand {
        if ((value == null) == (field == null)) {
            throw new InvalidScreenException("A comparison needs either a number or a field to compare with.");
        }
        if (field == null) {
            multiplier = null;
        } else if (multiplier == null) {
            multiplier = BigDecimal.ONE;
        }
    }

    public static Operand of(String value) {
        return new Operand(new BigDecimal(value), null, null);
    }

    public static Operand of(ScreenField field) {
        return new Operand(null, field, BigDecimal.ONE);
    }

    public static Operand of(ScreenField field, String multiplier) {
        return new Operand(null, field, new BigDecimal(multiplier));
    }

    public boolean isField() {
        return field != null;
    }

    /** True when the field's value is used as it is. */
    public boolean isPlainField() {
        return field != null && multiplier.compareTo(BigDecimal.ONE) == 0;
    }

    String describe() {
        if (!isField()) {
            return value.stripTrailingZeros().toPlainString();
        }
        return isPlainField() ? field.label() : multiplier.stripTrailingZeros().toPlainString() + " × " + field.label();
    }
}
