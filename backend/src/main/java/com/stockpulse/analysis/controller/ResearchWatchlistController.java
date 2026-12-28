package com.stockpulse.analysis.controller;

import com.stockpulse.analysis.dto.AnalysisDayResponse;
import com.stockpulse.analysis.dto.ResearchWatchlistResponse;
import com.stockpulse.analysis.dto.StockAnalysisResponse;
import com.stockpulse.analysis.dto.StrategyResponse;
import com.stockpulse.analysis.service.AnalysisQueryService;
import com.stockpulse.analysis.service.StrategyService;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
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
@RequestMapping("/api/v1")
@Tag(name = "Daily analysis",
        description = "What the daily analysis stored: research watchlists per strategy and the analysis history. "
                + "A watchlist names stocks for further research; it is not a list of recommendations.")
public class ResearchWatchlistController {

    private final AnalysisQueryService queryService;
    private final StrategyService strategyService;

    public ResearchWatchlistController(AnalysisQueryService queryService, StrategyService strategyService) {
        this.queryService = queryService;
        this.strategyService = strategyService;
    }

    @GetMapping("/strategies")
    @Operation(summary = "The strategies the daily analysis works through")
    public ApiResponse<List<StrategyResponse>> strategies() {
        return ApiResponse.ok(strategyService.listActive());
    }

    @GetMapping("/research-watchlist")
    @Operation(summary = "The research watchlist of a strategy on the latest analysed day")
    public ApiResponse<ResearchWatchlistResponse> watchlist(
            @RequestParam Long strategyId,
            @Parameter(description = "The latest analysed day up to this day, yyyy-MM-dd; today when left out")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ApiResponse.ok(queryService.watchlist(strategyId, asOf));
    }

    @GetMapping("/research-watchlist/days")
    @Operation(summary = "The days a strategy was analysed, newest first")
    public ApiResponse<List<AnalysisDayResponse>> days(
            @RequestParam Long strategyId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(queryService.days(strategyId, page, size));
    }

    @GetMapping("/stocks/{symbol}/analysis")
    @Operation(summary = "What the daily analysis stored about a stock, newest day first")
    public ApiResponse<List<StockAnalysisResponse>> ofStock(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(queryService.ofStock(exchange, symbol, page, size));
    }
}
