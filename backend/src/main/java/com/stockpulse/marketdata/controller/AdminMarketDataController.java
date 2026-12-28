package com.stockpulse.marketdata.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.marketdata.dto.ProviderInfoResponse;
import com.stockpulse.marketdata.dto.SyncRequest;
import com.stockpulse.marketdata.dto.SyncRunResponse;
import com.stockpulse.marketdata.provider.ActiveMarketDataProvider;
import com.stockpulse.marketdata.provider.ProviderCapabilities;
import com.stockpulse.marketdata.service.MarketDataSyncLauncher;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/market-data")
@Tag(name = "Market data administration", description = "Administrators only: provider and sync runs")
public class AdminMarketDataController {

    private final MarketDataSyncLauncher syncLauncher;
    private final MarketDataSyncService syncService;
    private final ActiveMarketDataProvider activeProvider;

    public AdminMarketDataController(MarketDataSyncLauncher syncLauncher, MarketDataSyncService syncService,
                                     ActiveMarketDataProvider activeProvider) {
        this.syncLauncher = syncLauncher;
        this.syncService = syncService;
        this.activeProvider = activeProvider;
    }

    @GetMapping("/provider")
    @Operation(summary = "The configured market data provider and what it supports")
    public ApiResponse<ProviderInfoResponse> provider() {
        ProviderCapabilities capabilities = activeProvider.get().capabilities();
        return ApiResponse.ok(new ProviderInfoResponse(activeProvider.get().id(), capabilities.sampleData(),
                capabilities.intraday(), capabilities.liveQuotes()));
    }

    @PostMapping("/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Start a sync of the stock list and daily prices; it runs in the background")
    public ApiResponse<SyncRunResponse> startSync(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestBody(required = false) SyncRequest request) {
        SyncRequest range = request != null ? request : new SyncRequest(null, null);
        return ApiResponse.ok(syncLauncher.launchManual("user:" + jwt.getSubject(), range.from(), range.to()));
    }

    @GetMapping("/sync-runs")
    @Operation(summary = "Sync runs, newest first")
    public ApiResponse<List<SyncRunResponse>> listRuns(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(syncService.listRuns(page, size));
    }

    @GetMapping("/sync-runs/{id}")
    @Operation(summary = "One sync run, e.g. to follow a running one")
    public ApiResponse<SyncRunResponse> getRun(@PathVariable Long id) {
        return ApiResponse.ok(syncService.getRun(id));
    }
}
