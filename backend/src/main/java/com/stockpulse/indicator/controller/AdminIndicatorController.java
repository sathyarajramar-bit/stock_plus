package com.stockpulse.indicator.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.indicator.dto.IndicatorRunResponse;
import com.stockpulse.indicator.service.IndicatorCalculationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/indicators")
@Tag(name = "Indicator administration", description = "Administrators only")
public class AdminIndicatorController {

    private final IndicatorCalculationService calculationService;

    public AdminIndicatorController(IndicatorCalculationService calculationService) {
        this.calculationService = calculationService;
    }

    @PostMapping("/recalculate")
    @Operation(summary = "Recalculate the stored indicators of every stock from the stored prices",
            description = "Runs after every market data sync by itself. Use it after changing prices by other "
                    + "means. Safe to repeat: unchanged days are not rewritten.")
    public ApiResponse<IndicatorRunResponse> recalculate(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(calculationService.recalculateAll(exchange));
    }
}
