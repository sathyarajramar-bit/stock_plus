package com.stockpulse.pattern.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.pattern.dto.PatternRunResponse;
import com.stockpulse.pattern.service.PatternDetectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/patterns")
@Tag(name = "Pattern administration", description = "Administrators only")
public class AdminPatternController {

    private final PatternDetectionService detectionService;

    public AdminPatternController(PatternDetectionService detectionService) {
        this.detectionService = detectionService;
    }

    @PostMapping("/detect")
    @Operation(summary = "Detect the patterns of every stock again from the stored prices",
            description = "Runs after every market data sync by itself. Use it after changing prices by other "
                    + "means. Safe to repeat: occurrences already stored are not rewritten.")
    public ApiResponse<PatternRunResponse> detect(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(detectionService.detectAll(exchange));
    }
}
