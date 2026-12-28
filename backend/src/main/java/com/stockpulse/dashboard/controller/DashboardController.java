package com.stockpulse.dashboard.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.dashboard.dto.DashboardResponse;
import com.stockpulse.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "The latest trading day at a glance")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    @Operation(summary = "Breadth, movers, sectors, scores, patterns and research watchlists of the latest day",
            description = "Worked out from the stocks StockPulse tracks: it is not an index. Prices are "
                    + "end-of-day. To learn when the data changes, listen on the WebSocket /ws/events.")
    public ApiResponse<DashboardResponse> dashboard(@RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(dashboardService.get(exchange));
    }
}
