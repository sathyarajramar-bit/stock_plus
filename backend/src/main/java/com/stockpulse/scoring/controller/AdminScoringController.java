package com.stockpulse.scoring.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.scoring.dto.ScoreRunResponse;
import com.stockpulse.scoring.dto.ScoringProfileRequest;
import com.stockpulse.scoring.dto.ScoringProfileUpdateResponse;
import com.stockpulse.scoring.service.ScoreCalculationService;
import com.stockpulse.scoring.service.ScoringProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/scoring")
@Tag(name = "Scoring administration", description = "Administrators only")
public class AdminScoringController {

    private final ScoringProfileService profileService;
    private final ScoreCalculationService calculationService;

    public AdminScoringController(ScoringProfileService profileService,
                                  ScoreCalculationService calculationService) {
        this.profileService = profileService;
        this.calculationService = calculationService;
    }

    @PutMapping("/profile")
    @Operation(summary = "Change the weights and classification thresholds",
            description = "Every stored score is recalculated with the new profile before the answer is sent.")
    public ApiResponse<ScoringProfileUpdateResponse> updateProfile(@Valid @RequestBody ScoringProfileRequest request) {
        return ApiResponse.ok(profileService.update(request));
    }

    @PostMapping("/recalculate")
    @Operation(summary = "Recalculate the stored scores of every stock",
            description = "Runs after every market data sync by itself. Safe to repeat: unchanged days are not "
                    + "rewritten.")
    public ApiResponse<ScoreRunResponse> recalculate(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(calculationService.recalculateAll(exchange));
    }
}
