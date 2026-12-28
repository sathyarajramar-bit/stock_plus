package com.stockpulse.backtest.controller;

import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.backtest.dto.BacktestDefaultsResponse;
import com.stockpulse.backtest.dto.BacktestRequest;
import com.stockpulse.backtest.dto.BacktestResponse;
import com.stockpulse.backtest.dto.BacktestSummaryResponse;
import com.stockpulse.backtest.dto.BacktestTradeResponse;
import com.stockpulse.backtest.service.BacktestService;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/backtests")
@Tag(name = "Backtesting", description = "Simulates trading a strategy's signals over stored history. A result "
        + "describes the past under the stated rules and costs; it does not predict future results.")
public class BacktestController {

    private final BacktestService backtestService;

    public BacktestController(BacktestService backtestService) {
        this.backtestService = backtestService;
    }

    @GetMapping("/defaults")
    @Operation(summary = "Starting values for a backtest, its limits, the days with stored prices and the rules "
            + "of the simulation")
    public ApiResponse<BacktestDefaultsResponse> defaults(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(backtestService.defaults(exchange));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Run a backtest and keep its result",
            description = "Signals are taken at the next trading day's open, never on the day that produced them.")
    public ApiResponse<BacktestResponse> run(@AuthenticationPrincipal Jwt jwt,
                                             @RequestParam(defaultValue = "NSE") Exchange exchange,
                                             @Valid @RequestBody BacktestRequest request) {
        return ApiResponse.ok(backtestService.run(TokenClaims.userId(jwt), exchange, request));
    }

    @GetMapping
    @Operation(summary = "The signed-in user's backtest results, newest first")
    public ApiResponse<List<BacktestSummaryResponse>> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(backtestService.list(TokenClaims.userId(jwt), page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "A backtest result with its figures and equity curve")
    public ApiResponse<BacktestResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ApiResponse.ok(backtestService.get(TokenClaims.userId(jwt), id));
    }

    @GetMapping("/{id}/trades")
    @Operation(summary = "The simulated trades of a result, in the order they were closed")
    public ApiResponse<List<BacktestTradeResponse>> trades(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        return ApiResponse.page(backtestService.listTrades(TokenClaims.userId(jwt), id, page, size));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a backtest result")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        backtestService.delete(TokenClaims.userId(jwt), id);
        return ApiResponse.ok(null);
    }
}
