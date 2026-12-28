package com.stockpulse.marketdata.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.dto.CalendarEntryRequest;
import com.stockpulse.marketdata.dto.CalendarEntryResponse;
import com.stockpulse.marketdata.service.TradingCalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/trading-calendar")
@Tag(name = "Trading calendar", description = "Administrators only: market holidays and special sessions")
public class AdminTradingCalendarController {

    private final TradingCalendarService calendarService;

    public AdminTradingCalendarController(TradingCalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping
    @Operation(summary = "Holidays and special sessions of a year")
    public ApiResponse<List<CalendarEntryResponse>> list(
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @RequestParam @Min(2000) @Max(2100) int year) {
        return ApiResponse.ok(calendarService.listEntries(exchange, year));
    }

    @PutMapping("/{date}")
    @Operation(summary = "Mark a date as a holiday or as a special trading session")
    public ApiResponse<CalendarEntryResponse> save(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Valid @RequestBody CalendarEntryRequest request) {
        return ApiResponse.ok(calendarService.saveEntry(exchange, date, request));
    }

    @DeleteMapping("/{date}")
    @Operation(summary = "Remove the entry of a date, so it follows the Monday-to-Friday rule again")
    public ApiResponse<Void> delete(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "NSE") Exchange exchange) {
        calendarService.deleteEntry(exchange, date);
        return ApiResponse.ok(null);
    }
}
