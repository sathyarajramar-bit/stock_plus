package com.stockpulse.stock.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.stock.dto.PriceHistoryResponse;
import com.stockpulse.stock.dto.StockDetailResponse;
import com.stockpulse.stock.dto.StockSummaryResponse;
import com.stockpulse.stock.service.StockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stocks")
@Tag(name = "Stocks", description = "Listed stocks and their daily price history")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    @GetMapping
    @Operation(summary = "Search stocks by symbol or name, with each stock's latest quote")
    public ApiResponse<List<StockSummaryResponse>> search(
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(required = false) @Size(max = 100) String sector,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(stockService.search(exchange, q, sector, page, size));
    }

    @GetMapping("/sectors")
    @Operation(summary = "Sectors that have at least one active stock")
    public ApiResponse<List<String>> sectors(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(stockService.sectors(exchange));
    }

    @GetMapping("/{symbol}")
    @Operation(summary = "A stock with its latest quote and 52-week range")
    public ApiResponse<StockDetailResponse> detail(@PathVariable @Size(max = 30) String symbol,
                                                   @RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(stockService.getDetail(exchange, symbol));
    }

    @GetMapping("/{symbol}/prices")
    @Operation(summary = "Daily OHLCV candles of a stock, oldest first; the last year by default")
    public ApiResponse<PriceHistoryResponse> prices(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "First day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(stockService.getPriceHistory(exchange, symbol, from, to));
    }
}
