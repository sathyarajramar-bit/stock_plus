package com.stockpulse.marketdata.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Decides which dates the market trades on: Monday to Friday, except where the
 * calendar says otherwise for a specific date.
 */
public final class TradingDayRule {

    /** No market is closed this long; reaching it means the calendar data is broken. */
    private static final int MAX_LOOKBACK_DAYS = 30;

    private TradingDayRule() {
    }

    /**
     * @param exceptions for each date that deviates from the weekday rule, whether it is a trading day
     */
    public static boolean isTradingDay(LocalDate date, Map<LocalDate, Boolean> exceptions) {
        Boolean exception = exceptions.get(date);
        if (exception != null) {
            return exception;
        }
        return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    /** The trading days in a range, both ends included, in order. */
    public static TreeSet<LocalDate> tradingDays(LocalDate from, LocalDate to, Map<LocalDate, Boolean> exceptions) {
        TreeSet<LocalDate> days = new TreeSet<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            if (isTradingDay(day, exceptions)) {
                days.add(day);
            }
        }
        return days;
    }

    /**
     * The most recent trading day whose session has ended: today once the market
     * has closed, otherwise the trading day before.
     *
     * @param now          current date and time at the exchange
     * @param closeTime    end of the trading session
     * @param isTradingDay the calendar
     */
    public static LocalDate lastCompletedTradingDay(LocalDateTime now, LocalTime closeTime,
                                                    Predicate<LocalDate> isTradingDay) {
        LocalDate candidate = now.toLocalTime().isBefore(closeTime) ? now.toLocalDate().minusDays(1) : now.toLocalDate();
        for (int i = 0; i < MAX_LOOKBACK_DAYS; i++) {
            if (isTradingDay.test(candidate)) {
                return candidate;
            }
            candidate = candidate.minusDays(1);
        }
        throw new IllegalStateException("No trading day in the " + MAX_LOOKBACK_DAYS + " days before " + now);
    }
}
