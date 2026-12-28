package com.stockpulse.indicator.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.indicator.dto.IndicatorSeriesResponse;
import com.stockpulse.indicator.dto.LatestIndicatorsResponse;
import com.stockpulse.indicator.service.IndicatorQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stocks/{symbol}/indicators")
@Tag(name = "Technical indicators",
        description = "Stored daily indicators: SMA, EMA, RSI, MACD, Bollinger Bands, ATR, Stochastic, average volume")
public class IndicatorController {

    private final IndicatorQueryService queryService;

    public IndicatorController(IndicatorQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @Operation(summary = "Daily indicators of a stock, oldest first; the last year by default")
    public ApiResponse<IndicatorSeriesResponse> series(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "First day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(queryService.getSeries(exchange, symbol, from, to));
    }

    @GetMapping("/latest")
    @Operation(summary = "Indicators of the stock's most recent trading day")
    public ApiResponse<LatestIndicatorsResponse> latest(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(queryService.getLatest(exchange, symbol));
    }
}
