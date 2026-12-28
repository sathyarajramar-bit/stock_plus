package com.stockpulse.screener.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * The fields of a stock on one trading day. A field without a value is simply
 * absent: a 200-day average on the 120th stored day, for example.
 */
public record DayValues(LocalDate date, Map<ScreenField, BigDecimal> values) {

    public DayValues {
        if (date == null) {
            throw new IllegalArgumentException("A day needs a date");
        }
        EnumMap<ScreenField, BigDecimal> copy = new EnumMap<>(ScreenField.class);
        values.forEach((field, value) -> {
            if (value != null) {
                copy.put(field, value);
            }
        });
        values = Collections.unmodifiableMap(copy);
    }

    /** The value of a field, or null when the day has none. */
    public BigDecimal get(ScreenField field) {
        return values.get(field);
    }
}
