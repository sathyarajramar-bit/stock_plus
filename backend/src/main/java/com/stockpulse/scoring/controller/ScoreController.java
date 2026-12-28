package com.stockpulse.scoring.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.scoring.core.Classification;
import com.stockpulse.scoring.dto.ScoreHistoryResponse;
import com.stockpulse.scoring.dto.ScoreRankingResponse;
import com.stockpulse.scoring.dto.ScoringProfileResponse;
import com.stockpulse.scoring.dto.StockScoreResponse;
import com.stockpulse.scoring.service.ScoreQueryService;
import com.stockpulse.scoring.service.ScoreQueryService.RankingResult;
import com.stockpulse.scoring.service.ScoringProfileService;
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
@Tag(name = "Scores",
        description = "A score from 0 to 100 per stock and trading day, built from technical conditions of past "
                + "prices. Scores and their classifications are research aids; they are not forecasts and not "
                + "recommendations to buy or sell.")
public class ScoreController {

    private final ScoreQueryService queryService;
    private final ScoringProfileService profileService;

    public ScoreController(ScoreQueryService queryService, ScoringProfileService profileService) {
        this.queryService = queryService;
        this.profileService = profileService;
    }

    @GetMapping("/scores")
    @Operation(summary = "Scores of all active stocks on the latest scored day, highest first")
    public ApiResponse<ScoreRankingResponse> ranking(
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "Only this classification")
            @RequestParam(required = false) Classification classification,
            @Parameter(description = "Rank the latest scored day up to this day, yyyy-MM-dd; today when left out")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        RankingResult result = queryService.rank(exchange, classification, asOf, page, size);
        return ApiResponse.page(result.response(), result.paging());
    }

    @GetMapping("/scores/methodology")
    @Operation(summary = "How scores are calculated: weights, the rule of each component, and the classifications")
    public ApiResponse<ScoringProfileResponse> methodology() {
        return ApiResponse.ok(profileService.getProfile());
    }

    @GetMapping("/stocks/{symbol}/score")
    @Operation(summary = "The latest score of a stock, with what each component found")
    public ApiResponse<StockScoreResponse> latest(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "The latest score up to this day, yyyy-MM-dd; today when left out")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ApiResponse.ok(queryService.getLatest(exchange, symbol, asOf));
    }

    @GetMapping("/stocks/{symbol}/scores")
    @Operation(summary = "The scores of a stock, oldest first; the last year by default")
    public ApiResponse<ScoreHistoryResponse> history(
            @PathVariable @Size(max = 30) String symbol,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @Parameter(description = "First day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(queryService.getHistory(exchange, symbol, from, to));
    }
}
