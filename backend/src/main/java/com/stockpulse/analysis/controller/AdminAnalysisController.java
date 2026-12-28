package com.stockpulse.analysis.controller;

import com.stockpulse.analysis.dto.AnalysisRunResponse;
import com.stockpulse.analysis.dto.StrategyRequest;
import com.stockpulse.analysis.dto.StrategyResponse;
import com.stockpulse.analysis.service.DailyAnalysisService;
import com.stockpulse.analysis.service.StrategyService;
import com.stockpulse.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Analysis administration", description = "Administrators only: analysis runs and strategies")
public class AdminAnalysisController {

    private final DailyAnalysisService analysisService;
    private final StrategyService strategyService;

    public AdminAnalysisController(DailyAnalysisService analysisService, StrategyService strategyService) {
        this.analysisService = analysisService;
        this.strategyService = strategyService;
    }

    @PostMapping("/analysis/run")
    @Operation(summary = "Run the analysis now and wait for it",
            description = "Analyses the latest trading day up to asOf from the stored prices, indicators, patterns "
                    + "and scores. It does not sync market data. Safe to repeat: results already stored with the "
                    + "same content are left untouched and counted as unchanged.")
    public ApiResponse<AnalysisRunResponse> run(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "yyyy-MM-dd; today when left out. A past day gives that day's watchlists.")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ApiResponse.ok(analysisService.runManually("user:" + jwt.getSubject(), asOf));
    }

    @GetMapping("/analysis/runs")
    @Operation(summary = "Analysis runs, newest first")
    public ApiResponse<List<AnalysisRunResponse>> runs(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(analysisService.listRuns(page, size));
    }

    @GetMapping("/strategies")
    @Operation(summary = "All strategies, including those switched off")
    public ApiResponse<List<StrategyResponse>> strategies() {
        return ApiResponse.ok(strategyService.listAll());
    }

    @PostMapping("/strategies")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a strategy; the next analysis includes it")
    public ApiResponse<StrategyResponse> create(@Valid @RequestBody StrategyRequest request) {
        return ApiResponse.ok(strategyService.create(request));
    }

    @PutMapping("/strategies/{id}")
    @Operation(summary = "Replace a strategy, or switch it on or off")
    public ApiResponse<StrategyResponse> update(@PathVariable Long id, @Valid @RequestBody StrategyRequest request) {
        return ApiResponse.ok(strategyService.update(id, request));
    }

    @DeleteMapping("/strategies/{id}")
    @Operation(summary = "Delete a strategy and the analysis stored for it")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        strategyService.delete(id);
        return ApiResponse.ok(null);
    }
}
