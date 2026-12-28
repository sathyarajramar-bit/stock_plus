package com.stockpulse.marketdata.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class TradingDayRuleTest {

    // June 2026: the 12th is a Friday, the 13th a Saturday, the 15th a Monday.
    private static final LocalDate FRIDAY = LocalDate.of(2026, 6, 12);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 6, 13);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 6, 14);
    private static final LocalDate MONDAY = LocalDate.of(2026, 6, 15);
    private static final LocalTime CLOSE = LocalTime.of(15, 30);

    @Test
    void weekdaysTradeAndWeekendsDoNot() {
        assertThat(TradingDayRule.isTradingDay(FRIDAY, Map.of())).isTrue();
        assertThat(TradingDayRule.isTradingDay(SATURDAY, Map.of())).isFalse();
        assertThat(TradingDayRule.isTradingDay(SUNDAY, Map.of())).isFalse();
        assertThat(TradingDayRule.isTradingDay(MONDAY, Map.of())).isTrue();
    }

    @Test
    void aHolidayClosesAWeekday() {
        assertThat(TradingDayRule.isTradingDay(MONDAY, Map.of(MONDAY, false))).isFalse();
    }

    @Test
    void aSpecialSessionOpensAWeekendDay() {
        assertThat(TradingDayRule.isTradingDay(SATURDAY, Map.of(SATURDAY, true))).isTrue();
    }

    @Test
    void tradingDaysOfARangeSkipWeekendsAndHolidays() {
        assertThat(TradingDayRule.tradingDays(FRIDAY, MONDAY.plusDays(2), Map.of(MONDAY, false)))
                .containsExactly(FRIDAY, MONDAY.plusDays(1), MONDAY.plusDays(2));
    }

    @Test
    void tradingDaysOfAnInvertedRangeAreEmpty() {
        assertThat(TradingDayRule.tradingDays(MONDAY, FRIDAY, Map.of())).isEmpty();
    }

    @Test
    void todayCountsOnlyOnceTheSessionHasEnded() {
        assertThat(lastCompleted(MONDAY.atTime(15, 29), Map.of())).isEqualTo(FRIDAY);
        assertThat(lastCompleted(MONDAY.atTime(15, 30), Map.of())).isEqualTo(MONDAY);
        assertThat(lastCompleted(MONDAY.atTime(23, 0), Map.of())).isEqualTo(MONDAY);
    }

    @Test
    void onAWeekendTheLastCompletedDayIsFriday() {
        assertThat(lastCompleted(SUNDAY.atTime(18, 0), Map.of())).isEqualTo(FRIDAY);
    }

    @Test
    void holidaysAreSkippedWhenLookingBack() {
        assertThat(lastCompleted(MONDAY.atTime(18, 0), Map.of(MONDAY, false, FRIDAY, false)))
                .isEqualTo(FRIDAY.minusDays(1));
    }

    @Test
    void aCalendarWithoutAnyTradingDayIsReportedAsBroken() {
        Predicate<LocalDate> neverOpen = date -> false;

        assertThatThrownBy(() -> TradingDayRule.lastCompletedTradingDay(MONDAY.atTime(18, 0), CLOSE, neverOpen))
                .isInstanceOf(IllegalStateException.class);
    }

    private static LocalDate lastCompleted(LocalDateTime now, Map<LocalDate, Boolean> exceptions) {
        return TradingDayRule.lastCompletedTradingDay(now, CLOSE, date -> TradingDayRule.isTradingDay(date, exceptions));
    }
}
