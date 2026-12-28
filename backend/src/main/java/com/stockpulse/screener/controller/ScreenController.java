package com.stockpulse.screener.controller;

import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.screener.dto.SaveScreenRequest;
import com.stockpulse.screener.dto.ScreenCatalogueResponse;
import com.stockpulse.screener.dto.ScreenResponse;
import com.stockpulse.screener.dto.ScreenRunRequest;
import com.stockpulse.screener.dto.ScreenRunResponse;
import com.stockpulse.screener.service.ScreenRunService;
import com.stockpulse.screener.service.ScreenRunService.RunResult;
import com.stockpulse.screener.service.ScreenService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/screens")
@Tag(name = "Screening",
        description = "Filters stocks by conditions on prices, indicators and candlestick patterns. A match says "
                + "that a stock met the conditions on the screened day; it is not a forecast or a recommendation.")
public class ScreenController {

    private final ScreenRunService runService;
    private final ScreenService screenService;

    public ScreenController(ScreenRunService runService, ScreenService screenService) {
        this.runService = runService;
        this.screenService = screenService;
    }

    @GetMapping("/catalogue")
    @Operation(summary = "The fields, operators and patterns a screen can use, the limits, and example screens")
    public ApiResponse<ScreenCatalogueResponse> catalogue() {
        return ApiResponse.ok(screenService.getCatalogue());
    }

    @PostMapping("/run")
    @Operation(summary = "Run a screen over all active stocks; returns one page of the matches")
    public ApiResponse<ScreenRunResponse> run(
            @Valid @RequestBody ScreenRunRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        RunResult result = runService.run(request, page, size);
        return ApiResponse.page(result.response(), result.paging());
    }

    @GetMapping
    @Operation(summary = "The signed-in user's saved screens, by name")
    public ApiResponse<List<ScreenResponse>> list(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(screenService.list(TokenClaims.userId(jwt)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Save a screen under a name")
    public ApiResponse<ScreenResponse> create(@AuthenticationPrincipal Jwt jwt,
                                              @Valid @RequestBody SaveScreenRequest request) {
        return ApiResponse.ok(screenService.create(TokenClaims.userId(jwt), request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "One of the signed-in user's saved screens")
    public ApiResponse<ScreenResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ApiResponse.ok(screenService.get(TokenClaims.userId(jwt), id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace the name, description and conditions of a saved screen")
    public ApiResponse<ScreenResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                              @Valid @RequestBody SaveScreenRequest request) {
        return ApiResponse.ok(screenService.update(TokenClaims.userId(jwt), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a saved screen")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        screenService.delete(TokenClaims.userId(jwt), id);
        return ApiResponse.ok(null);
    }
}
