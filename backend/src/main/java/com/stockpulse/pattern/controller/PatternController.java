package com.stockpulse.pattern.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.dto.PatternCatalogueResponse;
import com.stockpulse.pattern.dto.PatternScanResponse;
import com.stockpulse.pattern.dto.StockPatternsResponse;
import com.stockpulse.pattern.service.PatternQueryService;
import com.stockpulse.pattern.service.PatternQueryService.ScanResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Candlestick patterns",
        description = "Patterns detected in daily candles. A detection describes the shape of past candles; it is "
                + "not a forecast or a recommendation.")
public class PatternController {

    private final PatternQueryService queryService;

    public PatternController(PatternQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/patterns/catalogue")
    @Operation(summary = "The patterns the application detects, each with the rule it applies")
    public ApiResponse<PatternCatalogueResponse> catalogue() {
        return ApiResponse.ok(queryService.getCatalogue());
    }

    @GetMapping("/patterns")
    @Operation(summary = "Patterns across all active stocks, newest first; the last seven days by default")
    public ApiResponse<PatternScanResponse> scan(
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "Only this pattern") @RequestParam(required = false) CandlestickPattern pattern,
            @Parameter(description = "First day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        ScanResult result = queryService.scan(exchange, pattern, from, to, page, size);
        return ApiResponse.page(result.response(), result.paging());
    }

    @GetMapping("/stocks/{symbol}/patterns")
    @Operation(summary = "Patterns of a stock, oldest first; the last year by default")
    public ApiResponse<StockPatternsResponse> forStock(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "First day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(queryService.getForStock(exchange, symbol, from, to));
    }
}
