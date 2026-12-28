package com.stockpulse.marketdata.dto;

import com.stockpulse.marketdata.entity.TradingCalendarEntry;
import java.time.LocalDate;

public record CalendarEntryResponse(String exchange, LocalDate date, boolean tradingDay, String description) {

    public static CalendarEntryResponse from(TradingCalendarEntry entry) {
        return new CalendarEntryResponse(entry.getExchange().name(), entry.getDate(), entry.isTradingDay(),
                entry.getDescription());
    }
}
